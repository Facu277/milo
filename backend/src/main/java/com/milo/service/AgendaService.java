package com.milo.service;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.AgendaEmpleado;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.dto.agenda.AgendaFranjaRequest;
import com.milo.dto.agenda.AgendaFranjaResponse;
import com.milo.dto.agenda.DisponibilidadResponse;
import com.milo.dto.agenda.SlotDisponibleResponse;
import com.milo.dto.empleado.ServicioAsignadoResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.AgendaEmpleadoRepository;
import com.milo.repository.EmpleadoServicioRepository;
import com.milo.repository.NegocioRepository;
import com.milo.repository.ServicioRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Agendas de los empleados y cálculo de disponibilidad.
 *
 * <ul>
 *   <li><b>EMPLEADO</b> (o ADMIN que presta): gestiona sus propias franjas; el empleado sale
 *       del JWT.</li>
 *   <li><b>ADMIN</b>: ve y edita las franjas de cualquier empleado de su negocio.</li>
 *   <li><b>Disponibilidad</b>: {@link #calcularDisponibilidad} es público (portal) y lo
 *       reutilizará TurnoService para validar la reserva.</li>
 * </ul>
 *
 * <h2>Reglas de una franja</h2>
 * {@code horaFin > horaInicio}; el servicio (si se indica) debe ser del negocio, estar
 * activo y habilitado para el empleado en {@code empleado_servicio}; con duración flexible
 * ({@code duracionDefinidaPorAdmin = false}) el servicio y la duración personalizada son
 * obligatorios; la franja debe alcanzar para al menos un turno; y no puede solaparse con
 * otra del mismo empleado, día y servicio (una franja genérica, sin servicio, alcanza a
 * todos los servicios y se solapa con cualquiera).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgendaService {

    public static final String CODIGO_HORARIO_INVALIDO = "HORARIO_INVALIDO";
    public static final String CODIGO_SERVICIO_REQUERIDO = "SERVICIO_REQUERIDO";
    public static final String CODIGO_DURACION_PERSONALIZADA_REQUERIDA = "DURACION_PERSONALIZADA_REQUERIDA";
    public static final String CODIGO_FRANJA_MENOR_A_DURACION = "FRANJA_MENOR_A_DURACION";
    public static final String CODIGO_SERVICIO_NO_HABILITADO = "SERVICIO_NO_HABILITADO";
    public static final String CODIGO_SERVICIO_INACTIVO = "SERVICIO_INACTIVO";
    public static final String CODIGO_FRANJA_SOLAPADA = "FRANJA_SOLAPADA";

    private final AgendaEmpleadoRepository agendaRepository;
    private final EmpleadoServicioRepository empleadoServicioRepository;
    private final ServicioRepository servicioRepository;
    private final UsuarioNegocioRepository usuarioNegocioRepository;
    private final NegocioRepository negocioRepository;
    private final TurnoRepository turnoRepository;
    private final NegocioService negocioService;
    private final AuthContext authContext;
    private final Clock clock;

    // ------------------------------------------------------------------
    // EMPLEADO: agenda propia
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<AgendaFranjaResponse> listarMiAgenda() {
        Negocio negocio = negocioActual();
        UUID empleadoId = authContext.usuarioActual().id();
        return agendaRepository.findDeEmpleado(negocio.getId(), empleadoId).stream()
                .map(a -> aResponse(a, negocio))
                .toList();
    }

    /** Servicios que el empleado autenticado tiene habilitados (para armar su agenda). */
    @Transactional(readOnly = true)
    public List<ServicioAsignadoResponse> listarMisServicios() {
        UUID negocioId = authContext.negocioIdActual();
        UUID empleadoId = authContext.usuarioActual().id();
        return empleadoServicioRepository.findConServicioDeEmpleado(negocioId, empleadoId).stream()
                .map(es -> new ServicioAsignadoResponse(es.getServicio().getId(), es.getServicio().getNombre(),
                        es.getServicio().getDuracionMinutos(), es.getServicio().isActivo()))
                .toList();
    }

    @Transactional
    public AgendaFranjaResponse crearFranjaPropia(AgendaFranjaRequest request) {
        Negocio negocio = negocioActual();
        UsuarioNegocio empleado = buscarEmpleado(negocio.getId(), authContext.usuarioActual().id());
        return guardar(negocio, empleado, new AgendaEmpleado(), request);
    }

    /** @throws RecursoNoEncontradoException (404) franja inexistente o de otro empleado/negocio */
    @Transactional
    public AgendaFranjaResponse actualizarFranjaPropia(UUID agendaId, AgendaFranjaRequest request) {
        Negocio negocio = negocioActual();
        AgendaEmpleado agenda = buscarFranjaPropia(negocio.getId(), agendaId);
        return guardar(negocio, agenda.getEmpleado(), agenda, request);
    }

    /** @throws RecursoNoEncontradoException (404) franja inexistente o de otro empleado/negocio */
    @Transactional
    public void eliminarFranjaPropia(UUID agendaId) {
        AgendaEmpleado agenda = buscarFranjaPropia(authContext.negocioIdActual(), agendaId);
        agendaRepository.delete(agenda);
    }

    // ------------------------------------------------------------------
    // ADMIN: agendas de los empleados del negocio
    // ------------------------------------------------------------------

    /** @param empleadoId opcional; {@code null} = todas las franjas del negocio */
    @Transactional(readOnly = true)
    public List<AgendaFranjaResponse> listarAgendasNegocio(UUID empleadoId) {
        Negocio negocio = negocioActual();
        List<AgendaEmpleado> franjas;
        if (empleadoId != null) {
            buscarEmpleado(negocio.getId(), empleadoId);
            franjas = agendaRepository.findDeEmpleado(negocio.getId(), empleadoId);
        } else {
            franjas = agendaRepository.findDeNegocio(negocio.getId());
        }
        return franjas.stream().map(a -> aResponse(a, negocio)).toList();
    }

    /** @throws RecursoNoEncontradoException (404) empleado inexistente o de otro negocio */
    @Transactional
    public AgendaFranjaResponse crearFranjaAdmin(UUID empleadoId, AgendaFranjaRequest request) {
        Negocio negocio = negocioActual();
        UsuarioNegocio empleado = buscarEmpleado(negocio.getId(), empleadoId);
        return guardar(negocio, empleado, new AgendaEmpleado(), request);
    }

    /** @throws RecursoNoEncontradoException (404) franja inexistente o de otro negocio */
    @Transactional
    public AgendaFranjaResponse actualizarFranjaAdmin(UUID agendaId, AgendaFranjaRequest request) {
        Negocio negocio = negocioActual();
        AgendaEmpleado agenda = buscarFranja(negocio.getId(), agendaId);
        return guardar(negocio, agenda.getEmpleado(), agenda, request);
    }

    /** @throws RecursoNoEncontradoException (404) franja inexistente o de otro negocio */
    @Transactional
    public void eliminarFranjaAdmin(UUID agendaId) {
        agendaRepository.delete(buscarFranja(authContext.negocioIdActual(), agendaId));
    }

    // ------------------------------------------------------------------
    // Disponibilidad (portal público y TurnoService)
    // ------------------------------------------------------------------

    /**
     * Slots libres de un servicio en una fecha.
     *
     * <ol>
     *   <li>Negocio HABILITADO y servicio activo del negocio (si no, 404).</li>
     *   <li>Prestadores: empleados activos habilitados para el servicio en
     *       {@code empleado_servicio}; si se indica {@code empleadoId}, solo ese (404 si no
     *       presta el servicio).</li>
     *   <li>Franjas del día de la semana atadas al servicio o genéricas.</li>
     *   <li>Duración dual (CLAUDE.md §5): {@code servicio.duracionMinutos} si el negocio la
     *       define por Admin; si no, {@code duracionPersonalizadaMinutos} de la franja. Las
     *       franjas sin duración resoluble se ignoran.</li>
     *   <li>Slots desde el inicio de la franja cada {@code duración + intervalo}, mientras el
     *       slot termine dentro de la franja.</li>
     *   <li>Se excluyen los que ya empezaron (según el {@link Clock}) y los que chocan con un
     *       turno que bloquea ({@link TurnoRepository#findBloqueantes}) respetando el
     *       intervalo (buffer) de la franja antes y después del turno existente.</li>
     * </ol>
     *
     * @param empleadoId opcional; {@code null} = cualquier prestador habilitado
     * @return slots ordenados por hora de inicio y nombre del empleado (vacío para fechas pasadas)
     */
    @Transactional(readOnly = true)
    public DisponibilidadResponse calcularDisponibilidad(UUID negocioId, UUID servicioId, UUID empleadoId,
            LocalDate fecha) {
        Objects.requireNonNull(fecha, "fecha");
        Negocio negocio = negocioService.buscarHabilitado(negocioId);
        Servicio servicio = servicioRepository.findByIdAndNegocioIdAndActivoTrue(servicioId, negocio.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Servicio no encontrado."));

        List<UsuarioNegocio> prestadores = usuarioNegocioRepository.findPrestadoresActivos(negocio.getId(),
                servicio.getId());
        if (empleadoId != null) {
            prestadores = prestadores.stream().filter(p -> p.getId().equals(empleadoId)).toList();
            if (prestadores.isEmpty()) {
                throw new RecursoNoEncontradoException("Empleado no encontrado para ese servicio.");
            }
        }

        LocalDateTime ahora = LocalDateTime.now(clock);
        if (prestadores.isEmpty() || fecha.isBefore(ahora.toLocalDate())) {
            return sinSlots(negocio, servicio, fecha);
        }

        Map<UUID, UsuarioNegocio> prestadoresPorId = prestadores.stream()
                .collect(Collectors.toMap(UsuarioNegocio::getId, p -> p));
        List<AgendaEmpleado> franjas = agendaRepository.findAplicables(negocio.getId(), prestadoresPorId.keySet(),
                servicio.getId(), fecha.getDayOfWeek().getValue());
        if (franjas.isEmpty()) {
            return sinSlots(negocio, servicio, fecha);
        }

        Map<UUID, List<Turno>> ocupadosPorEmpleado = turnoRepository
                .findBloqueantes(negocio.getId(), prestadoresPorId.keySet(), fecha, OffsetDateTime.now(clock))
                .stream()
                .collect(Collectors.groupingBy(t -> t.getEmpleado().getId()));

        boolean esHoy = fecha.equals(ahora.toLocalDate());
        LocalTime horaActual = ahora.toLocalTime();
        Map<UUID, Set<LocalTime>> yaAgregados = new HashMap<>();
        List<SlotDisponibleResponse> slots = new ArrayList<>();

        for (AgendaEmpleado franja : franjas) {
            UsuarioNegocio empleado = prestadoresPorId.get(franja.getEmpleado().getId());
            Integer duracion = resolverDuracionMinutos(negocio, servicio, franja);
            if (empleado == null || duracion == null || duracion <= 0) {
                log.debug("Franja {} ignorada: sin duración resoluble para el servicio {}", franja.getId(),
                        servicio.getId());
                continue;
            }
            int intervalo = franja.getIntervaloMinutos() != null ? franja.getIntervaloMinutos() : 0;
            int inicioFranja = minutos(franja.getHoraInicio());
            int finFranja = minutos(franja.getHoraFin());
            List<Turno> ocupados = ocupadosPorEmpleado.getOrDefault(empleado.getId(), List.of());

            for (int inicio = inicioFranja; inicio + duracion <= finFranja; inicio += duracion + intervalo) {
                int fin = inicio + duracion;
                LocalTime horaInicio = hora(inicio);
                if (esHoy && !horaInicio.isAfter(horaActual)) {
                    continue;
                }
                if (chocaConTurno(ocupados, inicio, fin, intervalo)) {
                    continue;
                }
                if (yaAgregados.computeIfAbsent(empleado.getId(), id -> new HashSet<>()).add(horaInicio)) {
                    slots.add(new SlotDisponibleResponse(empleado.getId(), empleado.getNombreCompleto(),
                            horaInicio, hora(fin), duracion));
                }
            }
        }

        slots.sort(Comparator.comparing(SlotDisponibleResponse::horaInicio)
                .thenComparing(SlotDisponibleResponse::empleadoNombre));
        return new DisponibilidadResponse(negocio.getId(), servicio.getId(), servicio.getNombre(), fecha,
                List.copyOf(slots));
    }

    /**
     * Slot libre exacto para reservar (lo usará TurnoService antes de crear el turno en
     * {@code PENDIENTE_PAGO}). La BD sigue siendo la garantía final ante carreras.
     */
    @Transactional(readOnly = true)
    public Optional<SlotDisponibleResponse> buscarSlotDisponible(UUID negocioId, UUID servicioId, UUID empleadoId,
            LocalDate fecha, LocalTime horaInicio) {
        Objects.requireNonNull(empleadoId, "empleadoId");
        Objects.requireNonNull(horaInicio, "horaInicio");
        return calcularDisponibilidad(negocioId, servicioId, empleadoId, fecha).slots().stream()
                .filter(s -> s.horaInicio().equals(horaInicio))
                .findFirst();
    }

    /**
     * Regla de duración dual (CLAUDE.md §5) para reservar {@code servicio} dentro de {@code franja}.
     *
     * @return minutos, o {@code null} si no está definida (servicio sin duración en modo fijo o
     *         franja sin duración personalizada en modo flexible)
     */
    public static Integer resolverDuracionMinutos(Negocio negocio, Servicio servicio, AgendaEmpleado franja) {
        return negocio.isDuracionDefinidaPorAdmin()
                ? servicio.getDuracionMinutos()
                : franja.getDuracionPersonalizadaMinutos();
    }

    // ------------------------------------------------------------------
    // Alta / edición de franjas (común EMPLEADO y ADMIN)
    // ------------------------------------------------------------------

    private AgendaFranjaResponse guardar(Negocio negocio, UsuarioNegocio empleado, AgendaEmpleado agenda,
            AgendaFranjaRequest request) {
        LocalTime inicio = request.horaInicio();
        LocalTime fin = request.horaFin();
        if (!fin.isAfter(inicio)) {
            throw new SolicitudInvalidaException(CODIGO_HORARIO_INVALIDO,
                    "La hora de fin debe ser posterior a la hora de inicio.");
        }

        Servicio servicio = null;
        if (request.servicioId() != null) {
            servicio = servicioRepository.findByIdAndNegocioId(request.servicioId(), negocio.getId())
                    .orElseThrow(() -> new RecursoNoEncontradoException("Servicio no encontrado."));
            if (!servicio.isActivo()) {
                throw new ReglaNegocioException(CODIGO_SERVICIO_INACTIVO,
                        "No se puede configurar agenda para un servicio dado de baja.");
            }
            if (!empleadoServicioRepository.existeHabilitacion(negocio.getId(), empleado.getId(), servicio.getId())) {
                throw new ReglaNegocioException(CODIGO_SERVICIO_NO_HABILITADO,
                        "El empleado no está habilitado para prestar ese servicio.");
            }
        }

        Integer personalizada = request.duracionPersonalizadaMinutos();
        if (!negocio.isDuracionDefinidaPorAdmin()) {
            if (servicio == null) {
                throw new SolicitudInvalidaException(CODIGO_SERVICIO_REQUERIDO,
                        "Con duración flexible por empleado, cada franja debe indicar el servicio.");
            }
            if (personalizada == null) {
                throw new SolicitudInvalidaException(CODIGO_DURACION_PERSONALIZADA_REQUERIDA,
                        "Con duración flexible por empleado, indicá cuántos minutos te lleva el servicio.");
            }
        }

        Integer duracionEfectiva = duracionEfectiva(negocio, servicio, personalizada);
        int minutosFranja = minutos(fin) - minutos(inicio);
        if (duracionEfectiva != null && duracionEfectiva > minutosFranja) {
            throw new SolicitudInvalidaException(CODIGO_FRANJA_MENOR_A_DURACION,
                    "La franja de " + minutosFranja + " minutos no alcanza para un turno de "
                            + duracionEfectiva + " minutos.");
        }

        validarSinSolapamiento(negocio.getId(), empleado.getId(), agenda.getId(), request.diaSemana(),
                servicio != null ? servicio.getId() : null, inicio, fin);

        agenda.setNegocio(negocio);
        agenda.setEmpleado(empleado);
        agenda.setServicio(servicio);
        agenda.setDiaSemana(request.diaSemana());
        agenda.setHoraInicio(inicio);
        agenda.setHoraFin(fin);
        agenda.setIntervaloMinutos(request.intervaloMinutos() != null ? request.intervaloMinutos() : 0);
        agenda.setDuracionPersonalizadaMinutos(personalizada);
        AgendaEmpleado guardada = agendaRepository.save(agenda);
        log.info("Franja {} guardada empleado={} negocio={} dia={} {}-{}", guardada.getId(), empleado.getId(),
                negocio.getId(), guardada.getDiaSemana(), inicio, fin);
        return aResponse(guardada, negocio);
    }

    private void validarSinSolapamiento(UUID negocioId, UUID empleadoId, UUID agendaId, Integer diaSemana,
            UUID servicioId, LocalTime inicio, LocalTime fin) {
        for (AgendaEmpleado otra : agendaRepository.findByNegocioIdAndEmpleadoIdAndDiaSemana(negocioId, empleadoId,
                diaSemana)) {
            if (otra.getId().equals(agendaId)) {
                continue;
            }
            UUID otroServicioId = otra.getServicio() != null ? otra.getServicio().getId() : null;
            boolean mismoAlcance = servicioId == null || otroServicioId == null || servicioId.equals(otroServicioId);
            boolean seSolapan = inicio.isBefore(otra.getHoraFin()) && otra.getHoraInicio().isBefore(fin);
            if (mismoAlcance && seSolapan) {
                throw new ConflictoException(CODIGO_FRANJA_SOLAPADA,
                        "La franja se superpone con otra del mismo día y servicio ("
                                + otra.getHoraInicio() + " a " + otra.getHoraFin() + ").");
            }
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Negocio negocioActual() {
        return negocioRepository.findById(authContext.negocioIdActual())
                .orElseThrow(() -> new RecursoNoEncontradoException("Negocio no encontrado."));
    }

    private UsuarioNegocio buscarEmpleado(UUID negocioId, UUID empleadoId) {
        return usuarioNegocioRepository.findByIdAndNegocioId(empleadoId, negocioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado."));
    }

    private AgendaEmpleado buscarFranja(UUID negocioId, UUID agendaId) {
        return agendaRepository.findByIdAndNegocioId(agendaId, negocioId)
                .orElseThrow(AgendaService::franjaNoEncontrada);
    }

    /** Franja del negocio Y del usuario autenticado: la de un compañero responde 404. */
    private AgendaEmpleado buscarFranjaPropia(UUID negocioId, UUID agendaId) {
        AgendaEmpleado agenda = buscarFranja(negocioId, agendaId);
        if (!agenda.getEmpleado().getId().equals(authContext.usuarioActual().id())) {
            throw franjaNoEncontrada();
        }
        return agenda;
    }

    private static RecursoNoEncontradoException franjaNoEncontrada() {
        return new RecursoNoEncontradoException("Franja de agenda no encontrada.");
    }

    /** Duración de una franja para mostrarla: en modo fijo, la del servicio (si la franja tiene uno). */
    private static Integer duracionEfectiva(Negocio negocio, Servicio servicio, Integer personalizada) {
        if (negocio.isDuracionDefinidaPorAdmin()) {
            return servicio != null ? servicio.getDuracionMinutos() : null;
        }
        return personalizada;
    }

    /** Hay choque si los intervalos, ampliados con el buffer de la franja, se superponen. */
    private static boolean chocaConTurno(List<Turno> ocupados, int inicio, int fin, int intervalo) {
        for (Turno t : ocupados) {
            int inicioTurno = minutos(t.getHoraInicio());
            int finTurno = minutos(t.getHoraFin());
            if (inicio < finTurno + intervalo && inicioTurno < fin + intervalo) {
                return true;
            }
        }
        return false;
    }

    private static int minutos(LocalTime hora) {
        return hora.toSecondOfDay() / 60;
    }

    private static LocalTime hora(int minutosDelDia) {
        return LocalTime.of(minutosDelDia / 60, minutosDelDia % 60);
    }

    private static DisponibilidadResponse sinSlots(Negocio negocio, Servicio servicio, LocalDate fecha) {
        return new DisponibilidadResponse(negocio.getId(), servicio.getId(), servicio.getNombre(), fecha, List.of());
    }

    private static AgendaFranjaResponse aResponse(AgendaEmpleado a, Negocio negocio) {
        Servicio servicio = a.getServicio();
        return new AgendaFranjaResponse(a.getId(), a.getEmpleado().getId(), a.getEmpleado().getNombreCompleto(),
                servicio != null ? servicio.getId() : null, servicio != null ? servicio.getNombre() : null,
                a.getDiaSemana(), a.getHoraInicio(), a.getHoraFin(),
                a.getIntervaloMinutos() != null ? a.getIntervaloMinutos() : 0,
                a.getDuracionPersonalizadaMinutos(),
                duracionEfectiva(negocio, servicio, a.getDuracionPersonalizadaMinutos()));
    }
}
