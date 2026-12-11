package com.milo.service;

import com.milo.config.security.AuthContext;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.Negocio;
import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.EstadoTurno;
import com.milo.dto.owner.CambioEstadoNegocioRequest;
import com.milo.dto.owner.MetricasGlobalesResponse;
import com.milo.dto.owner.NegocioDetalleOwnerResponse;
import com.milo.dto.owner.NegocioResumenOwnerResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.ClienteRepository;
import com.milo.repository.NegocioRepository;
import com.milo.repository.NotificacionSimuladaRepository;
import com.milo.repository.ServicioRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.UsuarioNegocioRepository;
import com.milo.repository.projection.ConteoPorEstado;
import com.milo.repository.projection.ConteoPorNegocio;
import com.milo.repository.projection.ConteoPorNegocioEstado;
import com.milo.repository.projection.MontoPorNegocio;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gobernanza de la plataforma (rol OWNER, docs/01 §2.1): listado y detalle de negocios,
 * habilitación / deshabilitación con motivo y métricas globales SaaS.
 *
 * <p>El OWNER opera sobre todos los tenants, pero nunca ve datos personales de clientes:
 * solo conteos agregados (la cartera es exclusiva de cada negocio, Ley 25.326 arts. 4 y 10).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OwnerService {

    public static final String CODIGO_MOTIVO_REQUERIDO = "MOTIVO_SUSPENSION_REQUERIDO";
    public static final String CODIGO_ESTADO_SIN_CAMBIOS = "NEGOCIO_ESTADO_SIN_CAMBIOS";
    public static final int TAMANIO_RANKING = 10;

    /** Estados que docs/01 §2.1 cuenta como "turnos procesados". */
    static final Set<EstadoTurno> ESTADOS_PROCESADOS =
            Set.of(EstadoTurno.CONFIRMADO, EstadoTurno.EN_CURSO, EstadoTurno.FINALIZADO, EstadoTurno.CANCELADO);

    private final NegocioRepository negocioRepository;
    private final UsuarioNegocioRepository usuarioNegocioRepository;
    private final ServicioRepository servicioRepository;
    private final TurnoRepository turnoRepository;
    private final ClienteRepository clienteRepository;
    private final ClienteNegocioRepository clienteNegocioRepository;
    private final NotificacionSimuladaRepository notificacionSimuladaRepository;
    private final AuthContext authContext;
    private final Clock clock;

    // ------------------------------------------------------------------
    // Listado y detalle
    // ------------------------------------------------------------------

    /** Todos los negocios (cualquier estado) con sus conteos, sin N+1: 4 consultas agrupadas. */
    @Transactional(readOnly = true)
    public List<NegocioResumenOwnerResponse> listarNegocios() {
        List<Negocio> negocios = negocioRepository.findAllByOrderByNombreAsc();
        if (negocios.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = negocios.stream().map(Negocio::getId).toList();
        Map<UUID, Long> usuarios = aMapa(usuarioNegocioRepository.contarPorNegocio(ids));
        Map<UUID, Long> serviciosTotales = aMapa(servicioRepository.contarPorNegocio(ids));
        Map<UUID, Long> serviciosActivos = aMapa(servicioRepository.contarActivosPorNegocio(ids));
        Map<UUID, Map<EstadoTurno, Long>> turnos = turnosPorNegocioYEstado(turnoRepository.contarPorNegocioYEstado());

        return negocios.stream().map(n -> {
            Map<EstadoTurno, Long> porEstado = turnos.getOrDefault(n.getId(), mapaEstadosVacio());
            return new NegocioResumenOwnerResponse(
                    n.getId(), n.getNombre(), n.getRubro(), n.getEstado(), n.getMotivoSuspension(),
                    n.getCreatedAt(), n.getCantidadEmpleados(),
                    usuarios.getOrDefault(n.getId(), 0L),
                    serviciosActivos.getOrDefault(n.getId(), 0L),
                    serviciosTotales.getOrDefault(n.getId(), 0L),
                    total(porEstado), porEstado);
        }).toList();
    }

    /** @throws RecursoNoEncontradoException (404) si el negocio no existe */
    @Transactional(readOnly = true)
    public NegocioDetalleOwnerResponse obtenerNegocio(UUID negocioId) {
        return detalle(buscarNegocio(negocioId));
    }

    // ------------------------------------------------------------------
    // Habilitar / deshabilitar
    // ------------------------------------------------------------------

    /**
     * Cambia el estado del negocio. Deshabilitar exige motivo (docs/01 §2.1) y, por la
     * validación de sesión del filtro JWT, corta de inmediato el acceso de su ADMIN/EMPLEADO
     * y lo saca del portal público. Habilitar borra el motivo.
     *
     * @throws RecursoNoEncontradoException (404) negocio inexistente
     * @throws SolicitudInvalidaException   (400) deshabilitar sin motivo
     * @throws ConflictoException           (409) el negocio ya está en ese estado
     */
    @Transactional
    public NegocioDetalleOwnerResponse cambiarEstado(UUID negocioId, CambioEstadoNegocioRequest request) {
        Negocio negocio = buscarNegocio(negocioId);
        EstadoNegocio nuevo = request.estado();
        if (negocio.getEstado() == nuevo) {
            throw new ConflictoException(CODIGO_ESTADO_SIN_CAMBIOS,
                    "El negocio ya se encuentra " + nuevo.name().toLowerCase() + ".");
        }
        switch (nuevo) {
            case DESHABILITADO -> {
                String motivo = Textos.limpiar(request.motivo());
                if (motivo == null) {
                    throw new SolicitudInvalidaException(CODIGO_MOTIVO_REQUERIDO,
                            "Para deshabilitar un negocio es obligatorio informar el motivo.");
                }
                negocio.setEstado(EstadoNegocio.DESHABILITADO);
                negocio.setMotivoSuspension(motivo);
            }
            case HABILITADO -> {
                negocio.setEstado(EstadoNegocio.HABILITADO);
                negocio.setMotivoSuspension(null);
            }
        }
        negocioRepository.save(negocio);
        log.info("AUDITORIA negocio={} estado={} por owner={}", negocio.getId(), nuevo,
                authContext.usuarioActualOpcional().map(UsuarioAutenticado::id).orElse(null));
        return detalle(negocio);
    }

    // ------------------------------------------------------------------
    // Métricas globales SaaS
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public MetricasGlobalesResponse obtenerMetricasGlobales() {
        long habilitados = negocioRepository.countByEstado(EstadoNegocio.HABILITADO);
        long deshabilitados = negocioRepository.countByEstado(EstadoNegocio.DESHABILITADO);

        Map<EstadoTurno, Long> turnosPorEstado = mapaEstados(turnoRepository.contarPorEstado());
        long procesados = turnosPorEstado.entrySet().stream()
                .filter(e -> ESTADOS_PROCESADOS.contains(e.getKey()))
                .mapToLong(Map.Entry::getValue)
                .sum();

        return new MetricasGlobalesResponse(
                new MetricasGlobalesResponse.Negocios(habilitados + deshabilitados, habilitados, deshabilitados),
                turnosPorEstado,
                procesados,
                noNulo(turnoRepository.facturacionBrutaGlobal()),
                ranking(),
                new MetricasGlobalesResponse.UsuariosNegocio(usuarioNegocioRepository.count(),
                        usuarioNegocioRepository.countByActivoTrue()),
                clienteRepository.countByAnonimizadoFalse(),
                notificacionSimuladaRepository.count(),
                OffsetDateTime.now(clock));
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Negocio buscarNegocio(UUID negocioId) {
        return negocioRepository.findById(negocioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Negocio no encontrado."));
    }

    private NegocioDetalleOwnerResponse detalle(Negocio n) {
        List<NegocioDetalleOwnerResponse.EmpleadoItem> empleados = usuarioNegocioRepository
                .findByNegocioIdOrderByNombreCompletoAsc(n.getId()).stream()
                .map(u -> new NegocioDetalleOwnerResponse.EmpleadoItem(u.getId(), u.getNombreCompleto(),
                        u.getEmail(), u.getRol(), u.getEspecializacion(), u.isActivo()))
                .toList();
        List<NegocioDetalleOwnerResponse.ServicioItem> servicios = servicioRepository
                .findByNegocioIdOrderByNombreAsc(n.getId()).stream()
                .map(s -> new NegocioDetalleOwnerResponse.ServicioItem(s.getId(), s.getNombre(),
                        s.getEspecializacion(), s.getMontoArs(), s.getDuracionMinutos(), s.isActivo()))
                .toList();
        Map<EstadoTurno, Long> turnos = mapaEstados(turnoRepository.contarPorEstadoDeNegocio(n.getId()));
        NegocioDetalleOwnerResponse.Volumen volumen = new NegocioDetalleOwnerResponse.Volumen(
                turnos, total(turnos),
                noNulo(turnoRepository.facturacionBrutaDeNegocio(n.getId())),
                clienteNegocioRepository.contarDeNegocio(n.getId()));

        boolean cobroConfigurado = n.getCbu() != null || n.getCbuAlias() != null || n.getMpPublicKey() != null;
        return new NegocioDetalleOwnerResponse(n.getId(), n.getNombre(), n.getRubro(), n.getDescripcion(),
                n.getDireccionLocal(), n.getTelefono(), n.getEmail(), n.getEstado(), n.getMotivoSuspension(),
                n.getCantidadEmpleados(), n.isDuracionDefinidaPorAdmin(), cobroConfigurado,
                n.getFechaConsentimiento(), n.getCreatedAt(), empleados, servicios, volumen);
    }

    private List<MetricasGlobalesResponse.RankingNegocio> ranking() {
        Map<UUID, Long> procesados = aMapa(turnoRepository.contarProcesadosPorNegocio());
        Map<UUID, BigDecimal> facturacion = turnoRepository.facturacionBrutaPorNegocio().stream()
                .collect(Collectors.toMap(MontoPorNegocio::getNegocioId, m -> noNulo(m.getTotal())));
        if (procesados.isEmpty() && facturacion.isEmpty()) {
            return List.of();
        }

        record Fila(Negocio negocio, long turnos, BigDecimal facturacion) {
        }
        List<Fila> filas = new ArrayList<>();
        for (Negocio n : negocioRepository.findAllByOrderByNombreAsc()) {
            long turnos = procesados.getOrDefault(n.getId(), 0L);
            BigDecimal monto = facturacion.getOrDefault(n.getId(), BigDecimal.ZERO);
            if (turnos > 0 || monto.signum() > 0) {
                filas.add(new Fila(n, turnos, monto));
            }
        }
        filas.sort(Comparator.comparingLong(Fila::turnos).reversed()
                .thenComparing(Fila::facturacion, Comparator.reverseOrder())
                .thenComparing(f -> f.negocio().getNombre()));

        List<MetricasGlobalesResponse.RankingNegocio> ranking = new ArrayList<>();
        for (int i = 0; i < filas.size() && i < TAMANIO_RANKING; i++) {
            Fila f = filas.get(i);
            ranking.add(new MetricasGlobalesResponse.RankingNegocio(i + 1, f.negocio().getId(),
                    f.negocio().getNombre(), f.negocio().getEstado(), f.turnos(), f.facturacion()));
        }
        return Collections.unmodifiableList(ranking);
    }

    /** Mapa con los seis estados del turno en orden de la máquina de estados, todos en 0. */
    static Map<EstadoTurno, Long> mapaEstadosVacio() {
        Map<EstadoTurno, Long> mapa = new EnumMap<>(EstadoTurno.class);
        for (EstadoTurno e : EstadoTurno.values()) {
            mapa.put(e, 0L);
        }
        return mapa;
    }

    static Map<EstadoTurno, Long> mapaEstados(List<ConteoPorEstado> conteos) {
        Map<EstadoTurno, Long> mapa = mapaEstadosVacio();
        conteos.forEach(c -> mapa.put(c.getEstado(), noNulo(c.getTotal())));
        return mapa;
    }

    private static Map<UUID, Map<EstadoTurno, Long>> turnosPorNegocioYEstado(List<ConteoPorNegocioEstado> conteos) {
        Map<UUID, Map<EstadoTurno, Long>> resultado = new HashMap<>();
        conteos.forEach(c -> resultado.computeIfAbsent(c.getNegocioId(), id -> mapaEstadosVacio())
                .put(c.getEstado(), noNulo(c.getTotal())));
        return resultado;
    }

    private static Map<UUID, Long> aMapa(List<ConteoPorNegocio> conteos) {
        return conteos.stream().collect(Collectors.toMap(ConteoPorNegocio::getNegocioId, c -> noNulo(c.getTotal())));
    }

    private static long total(Map<EstadoTurno, Long> porEstado) {
        return porEstado.values().stream().mapToLong(Long::longValue).sum();
    }

    private static long noNulo(Long valor) {
        return valor == null ? 0L : valor;
    }

    private static BigDecimal noNulo(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }
}
