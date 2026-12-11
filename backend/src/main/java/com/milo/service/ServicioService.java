package com.milo.service;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.dto.publico.ServicioPublicoResponse;
import com.milo.dto.servicio.ServicioRequest;
import com.milo.dto.servicio.ServicioResponse;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.NegocioRepository;
import com.milo.repository.ServicioRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catálogo de servicios del negocio (ADMIN) y su vista pública.
 *
 * <p>Multi-tenant: el negocio sale del JWT; un servicio de otro negocio responde 404.
 * La baja es lógica ({@code activo = false}): los turnos históricos siguen apuntando al servicio.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ServicioService {

    public static final String CODIGO_DURACION_REQUERIDA = "DURACION_REQUERIDA";
    public static final String CODIGO_MONTO_INVALIDO = "MONTO_INVALIDO";

    private final ServicioRepository servicioRepository;
    private final NegocioRepository negocioRepository;
    private final NegocioService negocioService;
    private final AuthContext authContext;

    // ------------------------------------------------------------------
    // ADMIN
    // ------------------------------------------------------------------

    /** @param activo {@code null} = todos; {@code true}/{@code false} filtra por estado */
    @Transactional(readOnly = true)
    public List<ServicioResponse> listar(Boolean activo) {
        UUID negocioId = authContext.negocioIdActual();
        List<Servicio> servicios = activo == null
                ? servicioRepository.findByNegocioIdOrderByNombreAsc(negocioId)
                : servicioRepository.findByNegocioIdAndActivoOrderByNombreAsc(negocioId, activo);
        return servicios.stream().map(ServicioService::aResponse).toList();
    }

    /** @throws RecursoNoEncontradoException (404) inexistente o de otro negocio */
    @Transactional(readOnly = true)
    public ServicioResponse obtener(UUID servicioId) {
        return aResponse(buscarDelNegocio(authContext.negocioIdActual(), servicioId));
    }

    /**
     * @throws SolicitudInvalidaException (400) monto no positivo o duración faltante con
     *                                    duración fija por Admin
     */
    @Transactional
    public ServicioResponse crear(ServicioRequest request) {
        Negocio negocio = negocioActual();
        Servicio servicio = new Servicio();
        servicio.setNegocio(negocio);
        servicio.setActivo(true);
        aplicar(servicio, request, negocio);
        servicio = servicioRepository.save(servicio);
        log.info("Servicio creado id={} negocio={}", servicio.getId(), negocio.getId());
        return aResponse(servicio);
    }

    /** @throws RecursoNoEncontradoException (404) inexistente o de otro negocio */
    @Transactional
    public ServicioResponse actualizar(UUID servicioId, ServicioRequest request) {
        Negocio negocio = negocioActual();
        Servicio servicio = buscarDelNegocio(negocio.getId(), servicioId);
        aplicar(servicio, request, negocio);
        return aResponse(servicioRepository.save(servicio));
    }

    /**
     * Activa o da de baja lógica un servicio. Reactivar con duración fija por Admin exige que
     * el servicio tenga duración.
     *
     * @throws RecursoNoEncontradoException (404) inexistente o de otro negocio
     * @throws SolicitudInvalidaException   (400) reactivar sin duración con duración fija por Admin
     */
    @Transactional
    public ServicioResponse cambiarActivo(UUID servicioId, boolean activo) {
        Negocio negocio = negocioActual();
        Servicio servicio = buscarDelNegocio(negocio.getId(), servicioId);
        if (activo) {
            validarDuracion(negocio, servicio.getDuracionMinutos());
        }
        servicio.setActivo(activo);
        log.info("Servicio id={} negocio={} activo={}", servicio.getId(), negocio.getId(), activo);
        return aResponse(servicioRepository.save(servicio));
    }

    // ------------------------------------------------------------------
    // Portal público
    // ------------------------------------------------------------------

    /** Servicios activos de un negocio HABILITADO (404 si no existe o está deshabilitado). */
    @Transactional(readOnly = true)
    public List<ServicioPublicoResponse> listarPublicos(UUID negocioId) {
        Negocio negocio = negocioService.buscarHabilitado(negocioId);
        return servicioRepository.findByNegocioIdAndActivoOrderByNombreAsc(negocio.getId(), true).stream()
                .map(s -> new ServicioPublicoResponse(s.getId(), s.getNombre(), s.getDescripcion(),
                        s.getEspecializacion(), s.getMontoArs(),
                        negocio.isDuracionDefinidaPorAdmin() ? s.getDuracionMinutos() : null))
                .toList();
    }

    /**
     * Servicio activo de un negocio HABILITADO (portal público, disponibilidad y reserva).
     *
     * @throws RecursoNoEncontradoException (404) negocio no visible o servicio inexistente/inactivo
     */
    @Transactional(readOnly = true)
    public Servicio buscarActivoPublico(UUID negocioId, UUID servicioId) {
        Negocio negocio = negocioService.buscarHabilitado(negocioId);
        return servicioRepository.findByIdAndNegocioIdAndActivoTrue(servicioId, negocio.getId())
                .orElseThrow(ServicioService::noEncontrado);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private void aplicar(Servicio servicio, ServicioRequest request, Negocio negocio) {
        BigDecimal monto = request.montoArs();
        if (monto == null || monto.signum() <= 0) {
            throw new SolicitudInvalidaException(CODIGO_MONTO_INVALIDO, "El monto en ARS debe ser mayor a 0.");
        }
        validarDuracion(negocio, request.duracionMinutos());
        servicio.setNombre(request.nombre().trim());
        servicio.setDescripcion(Textos.limpiar(request.descripcion()));
        servicio.setEspecializacion(Textos.limpiar(request.especializacion()));
        servicio.setMontoArs(monto.setScale(2, RoundingMode.HALF_UP));
        servicio.setDuracionMinutos(request.duracionMinutos());
    }

    /** Regla de duración dual (CLAUDE.md §5): con duración fija por Admin, el servicio la define. */
    static void validarDuracion(Negocio negocio, Integer duracionMinutos) {
        if (negocio.isDuracionDefinidaPorAdmin() && duracionMinutos == null) {
            throw new SolicitudInvalidaException(CODIGO_DURACION_REQUERIDA,
                    "La duración del servicio es obligatoria porque el negocio define la duración por servicio.");
        }
    }

    private Servicio buscarDelNegocio(UUID negocioId, UUID servicioId) {
        return servicioRepository.findByIdAndNegocioId(servicioId, negocioId)
                .orElseThrow(ServicioService::noEncontrado);
    }

    private Negocio negocioActual() {
        return negocioRepository.findById(authContext.negocioIdActual())
                .orElseThrow(() -> new RecursoNoEncontradoException("Negocio no encontrado."));
    }

    private static RecursoNoEncontradoException noEncontrado() {
        return new RecursoNoEncontradoException("Servicio no encontrado.");
    }

    static ServicioResponse aResponse(Servicio s) {
        return new ServicioResponse(s.getId(), s.getNombre(), s.getDescripcion(), s.getEspecializacion(),
                s.getMontoArs(), s.getDuracionMinutos(), s.isActivo());
    }
}
