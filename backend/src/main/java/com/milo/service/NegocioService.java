package com.milo.service;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.auth.AuthResponse;
import com.milo.dto.auth.EmailNormalizer;
import com.milo.dto.negocio.ActualizarNegocioRequest;
import com.milo.dto.negocio.NegocioConfiguracionResponse;
import com.milo.dto.negocio.RegistroNegocioRequest;
import com.milo.dto.publico.NegocioPublicoResponse;
import com.milo.exception.ConsentimientoRequeridoException;
import com.milo.exception.EmailYaRegistradoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.NegocioRepository;
import com.milo.repository.ServicioRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Alta pública de negocios, configuración del negocio por su ADMIN y datos públicos para
 * el portal de reservas.
 *
 * <p>Multi-tenant: la configuración siempre opera sobre el {@code negocioId} del JWT
 * ({@link AuthContext#negocioIdActual()}), nunca sobre un id recibido en el request.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NegocioService {

    public static final String CODIGO_CBU_INVALIDO = "CBU_INVALIDO";
    public static final String CODIGO_SERVICIOS_SIN_DURACION = "SERVICIOS_SIN_DURACION";

    private static final Pattern CBU = Pattern.compile("^[0-9]{22}$");

    private final NegocioRepository negocioRepository;
    private final UsuarioNegocioRepository usuarioNegocioRepository;
    private final ServicioRepository servicioRepository;
    private final AuthService authService;
    private final PasswordEncoder passwordEncoder;
    private final AuthContext authContext;
    private final Clock clock;

    // ------------------------------------------------------------------
    // Registro público (negocio + primer ADMIN en una transacción)
    // ------------------------------------------------------------------

    /**
     * Crea el negocio (HABILITADO) y su ADMIN, y devuelve el token del ADMIN ya emitido.
     *
     * @throws ConsentimientoRequeridoException (400) sin {@code aceptoLey25326 = true}
     * @throws SolicitudInvalidaException       (400) CBU con formato inválido
     * @throws EmailYaRegistradoException       (409) email del ADMIN ya usado por cualquier cuenta
     */
    @Transactional
    public AuthResponse registrarNegocio(RegistroNegocioRequest request) {
        if (!Boolean.TRUE.equals(request.aceptoLey25326())) {
            throw new ConsentimientoRequeridoException();
        }
        RegistroNegocioRequest.AdminNegocio datosAdmin = request.admin();
        String emailAdmin = EmailNormalizer.normalizar(datosAdmin.email());
        if (authService.emailRegistrado(emailAdmin)) {
            throw new EmailYaRegistradoException();
        }

        Negocio negocio = new Negocio();
        negocio.setNombre(request.nombre().trim());
        negocio.setRubro(request.rubro().trim());
        negocio.setDescripcion(Textos.limpiar(request.descripcion()));
        negocio.setDireccionLocal(request.direccionLocal().trim());
        negocio.setTelefono(Textos.limpiar(request.telefono()));
        negocio.setEmail(Textos.limpiar(request.email()));
        negocio.setCantidadEmpleados(request.cantidadEmpleados() != null ? request.cantidadEmpleados() : 1);
        negocio.setDuracionDefinidaPorAdmin(!Boolean.FALSE.equals(request.duracionDefinidaPorAdmin()));
        negocio.setCbu(validarCbu(request.cbu()));
        negocio.setCbuAlias(Textos.limpiar(request.cbuAlias()));
        negocio.setEstado(EstadoNegocio.HABILITADO);
        negocio.setMotivoSuspension(null);
        negocio.setAceptoLey25326(true);
        negocio.setFechaConsentimiento(OffsetDateTime.now(clock));
        negocio = negocioRepository.save(negocio);

        UsuarioNegocio admin = new UsuarioNegocio();
        admin.setNegocio(negocio);
        admin.setNombreCompleto(datosAdmin.nombreCompleto().trim());
        admin.setEmail(emailAdmin);
        admin.setTelefono(Textos.limpiar(datosAdmin.telefono()));
        admin.setPasswordHash(passwordEncoder.encode(datosAdmin.password()));
        admin.setRol(RolSistema.ADMIN);
        admin.setActivo(true);
        try {
            admin = usuarioNegocioRepository.saveAndFlush(admin);
        } catch (DataIntegrityViolationException ex) {
            // Carrera entre el control de email y el insert (uk_usuarios_negocio_email_lower).
            // Los demás CHECK de negocios ya se validaron antes del flush.
            throw new EmailYaRegistradoException();
        }
        log.info("AUDITORIA alta de negocio id={} admin={}", negocio.getId(), admin.getId());
        return authService.emitirTokenUsuarioNegocio(admin);
    }

    // ------------------------------------------------------------------
    // Configuración del negocio (ADMIN)
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public NegocioConfiguracionResponse obtenerConfiguracion() {
        return aConfiguracion(negocioActual());
    }

    /**
     * Reemplaza los campos editables del negocio. Pasar a duración fija por Admin exige que
     * todos los servicios activos tengan {@code duracionMinutos}.
     *
     * @throws SolicitudInvalidaException (400) CBU inválido
     * @throws ReglaNegocioException      (422) servicios activos sin duración al activar la duración fija
     */
    @Transactional
    public NegocioConfiguracionResponse actualizarConfiguracion(ActualizarNegocioRequest request) {
        Negocio negocio = negocioActual();
        boolean pasaADuracionFija = request.duracionDefinidaPorAdmin() && !negocio.isDuracionDefinidaPorAdmin();
        if (pasaADuracionFija) {
            List<Servicio> sinDuracion = servicioRepository
                    .findByNegocioIdAndActivoTrueAndDuracionMinutosIsNullOrderByNombreAsc(negocio.getId());
            if (!sinDuracion.isEmpty()) {
                throw new ReglaNegocioException(CODIGO_SERVICIOS_SIN_DURACION,
                        "Para que la duración la defina el Admin, todos los servicios activos deben tener "
                                + "duración. Completala en: "
                                + sinDuracion.stream().map(Servicio::getNombre).collect(Collectors.joining(", "))
                                + ".");
            }
        }

        negocio.setDescripcion(Textos.limpiar(request.descripcion()));
        negocio.setDireccionLocal(request.direccionLocal().trim());
        negocio.setTelefono(Textos.limpiar(request.telefono()));
        negocio.setEmail(Textos.limpiar(request.email()));
        negocio.setCantidadEmpleados(request.cantidadEmpleados());
        negocio.setCbu(validarCbu(request.cbu()));
        negocio.setCbuAlias(Textos.limpiar(request.cbuAlias()));
        negocio.setMpPublicKey(Textos.limpiar(request.mpPublicKey()));
        negocio.setDuracionDefinidaPorAdmin(request.duracionDefinidaPorAdmin());
        negocio = negocioRepository.save(negocio);
        log.info("Configuración actualizada negocio={} duracionDefinidaPorAdmin={}",
                negocio.getId(), negocio.isDuracionDefinidaPorAdmin());
        return aConfiguracion(negocio);
    }

    // ------------------------------------------------------------------
    // Portal público
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<NegocioPublicoResponse> listarNegociosPublicos() {
        return negocioRepository.findByEstadoOrderByNombreAsc(EstadoNegocio.HABILITADO).stream()
                .map(NegocioService::aPublico)
                .toList();
    }

    /** @throws RecursoNoEncontradoException (404) inexistente o DESHABILITADO (no se revela) */
    @Transactional(readOnly = true)
    public NegocioPublicoResponse obtenerNegocioPublico(UUID negocioId) {
        return aPublico(buscarHabilitado(negocioId));
    }

    /**
     * Negocio visible en el portal (HABILITADO). Lo reutilizan los demás servicios públicos.
     *
     * @throws RecursoNoEncontradoException (404) inexistente o DESHABILITADO
     */
    @Transactional(readOnly = true)
    public Negocio buscarHabilitado(UUID negocioId) {
        return negocioRepository.findByIdAndEstado(negocioId, EstadoNegocio.HABILITADO)
                .orElseThrow(() -> new RecursoNoEncontradoException("Negocio no encontrado."));
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Negocio negocioActual() {
        UUID negocioId = authContext.negocioIdActual();
        return negocioRepository.findById(negocioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Negocio no encontrado."));
    }

    /** Defensa en servicio del CHECK {@code ck_negocios_cbu} (además del {@code @Pattern} del DTO). */
    static String validarCbu(String cbu) {
        String limpio = Textos.limpiar(cbu);
        if (limpio != null && !CBU.matcher(limpio).matches()) {
            throw new SolicitudInvalidaException(CODIGO_CBU_INVALIDO,
                    "El CBU debe tener exactamente 22 dígitos, sin espacios ni guiones.");
        }
        return limpio;
    }

    private static NegocioConfiguracionResponse aConfiguracion(Negocio n) {
        return new NegocioConfiguracionResponse(n.getId(), n.getNombre(), n.getRubro(), n.getDescripcion(),
                n.getDireccionLocal(), n.getTelefono(), n.getEmail(), n.getCantidadEmpleados(),
                n.isDuracionDefinidaPorAdmin(), n.getEstado(), n.getCbu(), n.getCbuAlias(), n.getMpPublicKey(),
                n.isAceptoLey25326(), n.getFechaConsentimiento(), n.getCreatedAt());
    }

    private static NegocioPublicoResponse aPublico(Negocio n) {
        return new NegocioPublicoResponse(n.getId(), n.getNombre(), n.getRubro(), n.getDescripcion(),
                n.getDireccionLocal(), n.getTelefono(), n.getEmail());
    }
}
