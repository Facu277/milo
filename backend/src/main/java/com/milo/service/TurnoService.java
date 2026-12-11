package com.milo.service;

import com.milo.config.ReservaProperties;
import com.milo.config.security.AuthContext;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.ClienteNegocio;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.agenda.SlotDisponibleResponse;
import com.milo.dto.turno.ReasignacionEmpleadoRequest;
import com.milo.dto.turno.ReservaRequest;
import com.milo.dto.turno.TurnoManualRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SlotNoDisponibleException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.exception.TransicionEstadoInvalidaException;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.ClienteRepository;
import com.milo.repository.EmpleadoServicioRepository;
import com.milo.repository.NegocioRepository;
import com.milo.repository.ServicioRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Motor de turnos (docs/02 §2-3).
 *
 * <ul>
 *   <li><b>CLIENTE</b>: inicia la reserva (turno {@code PENDIENTE_PAGO} con bloqueo de 10 min)
 *       y consulta "Mis Turnos".</li>
 *   <li><b>EMPLEADO</b> (o ADMIN que presta): ve SUS turnos y los marca {@code EN_CURSO} /
 *       {@code FINALIZADO}; el turno de un compañero responde 404.</li>
 *   <li><b>ADMIN</b>: agenda global del negocio con filtros, alta manual para un cliente de su
 *       cartera, reasignación de prestador y cambios de estado en cualquier turno del negocio.</li>
 *   <li><b>Sistema</b>: {@link #liberarBloqueosVencidos()} (LiberacionBloqueosScheduler).</li>
 * </ul>
 *
 * <h2>Reserva</h2>
 * Negocio HABILITADO, servicio activo, par empleado/servicio habilitado en
 * {@code empleado_servicio} (o "cualquiera": el primer prestador libre en ese horario, por
 * nombre), slot realmente libre según {@link AgendaService} (duración dual y buffer incluidos)
 * y, como garantía final ante carreras, {@code uk_turnos_slot_activo} /
 * {@code ex_turnos_sin_solapamiento} traducidas a {@link SlotNoDisponibleException} (409).
 * Antes de escribir se liberan en la misma transacción los checkouts vencidos que todavía ocupan
 * ese horario ({@link #liberarBloqueosVencidosQueSolapan}), sin esperar al scheduler; igual en el
 * alta manual, la reasignación y la reprogramación.
 * {@code metodoPago} queda {@code null} hasta acreditar el pago.
 *
 * <h2>Alta manual del ADMIN (decisión)</h2>
 * Nace {@code CONFIRMADO} con el {@code metodoPago} que informa el ADMIN (el negocio ya cobró
 * en el local o por transferencia) y dispara el Email 1. No pasa por {@code PENDIENTE_PAGO}:
 * el cliente no está en un checkout y un bloqueo de 10 min vencería sin que nadie pague.
 * Solo para clientes de la cartera ({@code cliente_negocio}) no anonimizados.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TurnoService {

    public static final String CODIGO_NEGOCIO_NO_DISPONIBLE = "NEGOCIO_NO_DISPONIBLE";
    public static final String CODIGO_EMPLEADO_INACTIVO = "EMPLEADO_INACTIVO";
    public static final String CODIGO_TURNO_FUERA_DE_FECHA = "TURNO_FUERA_DE_FECHA";
    public static final String CODIGO_TURNO_CANCELADO_POR_IMPREVISTO = "TURNO_CANCELADO_POR_IMPREVISTO";
    public static final String CODIGO_TURNO_NO_REASIGNABLE = "TURNO_NO_REASIGNABLE";
    public static final String CODIGO_MISMO_EMPLEADO = "MISMO_EMPLEADO";
    public static final String CODIGO_RANGO_FECHAS_INVALIDO = "RANGO_FECHAS_INVALIDO";
    public static final String MOTIVO_EXPIRACION =
            "Bloqueo de 10 minutos vencido sin pago acreditado. Horario liberado automáticamente.";

    /** Rango máximo de las consultas de agenda (días). */
    public static final int RANGO_MAXIMO_DIAS = 93;
    static final int DIAS_POR_DEFECTO_AGENDA = 7;
    static final int DIAS_POR_DEFECTO_EMPLEADO = 14;

    private final TurnoRepository turnoRepository;
    private final NegocioRepository negocioRepository;
    private final ServicioRepository servicioRepository;
    private final UsuarioNegocioRepository usuarioNegocioRepository;
    private final EmpleadoServicioRepository empleadoServicioRepository;
    private final ClienteRepository clienteRepository;
    private final ClienteNegocioRepository clienteNegocioRepository;
    private final AgendaService agendaService;
    private final NotificacionSimuladaService notificacionService;
    private final CodigoReservaGenerator codigoReservaGenerator;
    private final ReservaProperties reservaProperties;
    private final AuthContext authContext;
    private final Clock clock;

    // ------------------------------------------------------------------
    // CLIENTE
    // ------------------------------------------------------------------

    /**
     * Inicia el checkout: crea el turno en {@code PENDIENTE_PAGO} con
     * {@code bloqueoExpiraEn = now + 10 min}.
     *
     * @throws RecursoNoEncontradoException (404) negocio, servicio o empleado inexistentes
     * @throws ReglaNegocioException        (422) negocio deshabilitado, servicio inactivo,
     *                                      empleado inactivo o no habilitado para el servicio
     * @throws SlotNoDisponibleException    (409) el horario no está libre
     */
    @Transactional
    public TurnoResponse iniciarReserva(ReservaRequest request) {
        UsuarioAutenticado usuario = authContext.usuarioActual();
        // FOR UPDATE del cliente ANTES de contar sus checkouts abiertos: serializa los
        // iniciarReserva concurrentes del mismo cliente; sin el lock, N requests simultáneas
        // verían todas el mismo conteo y superarían el máximo. Mismo orden de locks que la
        // supresión ARCO (cliente primero, después turnos): sin riesgo de deadlock entre ambas.
        Cliente cliente = clienteRepository.bloquearPorId(usuario.id())
                .filter(c -> !c.isAnonimizado())
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente no encontrado."));
        verificarLimitePendientes(cliente);
        Negocio negocio = buscarNegocioQueAceptaReservas(request.negocioId());
        Servicio servicio = buscarServicioActivo(negocio, request.servicioId());
        SlotDisponibleResponse slot = resolverSlot(negocio, servicio, request.empleadoId(), request.fecha(),
                request.horaInicio());
        UsuarioNegocio empleado = empleadoDelSlot(negocio, slot);
        liberarBloqueosVencidosQueSolapan(negocio.getId(), slot, request.fecha());

        Turno turno = nuevoTurno(negocio, cliente, empleado, servicio, request.fecha(), slot, EstadoTurno.PENDIENTE_PAGO);
        turno.setMontoArs(servicio.getMontoArs());
        turno.setBloqueoExpiraEn(OffsetDateTime.now(clock).plus(reservaProperties.bloqueo()));
        turno = guardar(turno);
        log.info("Reserva iniciada turno={} codigo={} negocio={} empleado={} {} {} bloqueo hasta {}", turno.getId(),
                turno.getCodigoReserva(), negocio.getId(), slot.empleadoId(), turno.getFecha(), turno.getHoraInicio(),
                turno.getBloqueoExpiraEn());
        return aResponse(turno);
    }

    /**
     * Límite blando anti-acaparamiento: sin él un cliente podría bloquear toda una agenda con
     * checkouts que nunca paga (cada uno retiene el slot 10 min y se puede renovar).
     *
     * @throws ConflictoException (409) {@code LIMITE_RESERVAS_PENDIENTES}
     */
    private void verificarLimitePendientes(Cliente cliente) {
        int maximo = reservaProperties.maxPendientesPorCliente();
        long abiertas = turnoRepository.contarPendientesVigentesDeCliente(cliente.getId(), OffsetDateTime.now(clock));
        if (abiertas >= maximo) {
            throw new ConflictoException("LIMITE_RESERVAS_PENDIENTES", "Ya tenés " + abiertas
                    + " reservas pendientes de pago. Completá el pago o esperá a que venzan antes de iniciar otra.");
        }
    }

    @Transactional(readOnly = true)
    public List<TurnoResponse> listarMisTurnos() {
        UUID clienteId = authContext.usuarioActual().id();
        return turnoRepository.findDeCliente(clienteId).stream().map(this::aResponse).toList();
    }

    /** @throws RecursoNoEncontradoException (404) inexistente o de otro cliente */
    @Transactional(readOnly = true)
    public TurnoResponse obtenerMiTurno(UUID turnoId) {
        UUID clienteId = authContext.usuarioActual().id();
        return turnoRepository.findConDetalleByIdAndClienteId(turnoId, clienteId)
                .map(this::aResponse)
                .orElseThrow(TurnoService::turnoNoEncontrado);
    }

    // ------------------------------------------------------------------
    // EMPLEADO (prestador autenticado)
    // ------------------------------------------------------------------

    /**
     * Turnos del prestador autenticado. Por defecto, desde hoy y los próximos 14 días.
     *
     * @param estado filtro opcional
     */
    @Transactional(readOnly = true)
    public List<TurnoResponse> listarTurnosPropios(LocalDate desde, LocalDate hasta, EstadoTurno estado) {
        UUID negocioId = authContext.negocioIdActual();
        UUID empleadoId = authContext.usuarioActual().id();
        Rango rango = rango(null, desde, hasta, DIAS_POR_DEFECTO_EMPLEADO);
        return turnoRepository.findDeEmpleadoEntreFechas(negocioId, empleadoId, rango.desde(), rango.hasta()).stream()
                .filter(t -> estado == null || t.getEstado() == estado)
                .map(this::aResponse)
                .toList();
    }

    /** @throws RecursoNoEncontradoException (404) inexistente, de otro negocio o de otro prestador */
    @Transactional(readOnly = true)
    public TurnoResponse obtenerTurnoPropio(UUID turnoId) {
        Turno turno = turnoRepository.findConDetalleByIdAndNegocioId(turnoId, authContext.negocioIdActual())
                .filter(t -> t.getEmpleado().getId().equals(authContext.usuarioActual().id()))
                .orElseThrow(TurnoService::turnoNoEncontrado);
        return aResponse(turno);
    }

    @Transactional
    public TurnoResponse marcarEnCursoPropio(UUID turnoId) {
        return iniciar(bloquearTurnoPropio(turnoId));
    }

    @Transactional
    public TurnoResponse finalizarPropio(UUID turnoId) {
        return finalizar(bloquearTurnoPropio(turnoId));
    }

    // ------------------------------------------------------------------
    // ADMIN
    // ------------------------------------------------------------------

    /**
     * Agenda global del negocio. {@code fecha} tiene prioridad sobre {@code desde/hasta}; por
     * defecto, desde hoy y los próximos 7 días.
     *
     * @throws RecursoNoEncontradoException (404) {@code empleadoId} de otro negocio
     * @throws SolicitudInvalidaException   (400) rango inválido o mayor a {@value #RANGO_MAXIMO_DIAS} días
     */
    @Transactional(readOnly = true)
    public List<TurnoResponse> listarAgendaNegocio(LocalDate fecha, LocalDate desde, LocalDate hasta,
            UUID empleadoId, EstadoTurno estado) {
        UUID negocioId = authContext.negocioIdActual();
        if (empleadoId != null) {
            buscarUsuarioNegocio(negocioId, empleadoId);
        }
        Rango rango = rango(fecha, desde, hasta, DIAS_POR_DEFECTO_AGENDA);
        return turnoRepository.findDeNegocioEntreFechas(negocioId, rango.desde(), rango.hasta()).stream()
                .filter(t -> empleadoId == null || t.getEmpleado().getId().equals(empleadoId))
                .filter(t -> estado == null || t.getEstado() == estado)
                .map(this::aResponse)
                .toList();
    }

    /** @throws RecursoNoEncontradoException (404) inexistente o de otro negocio */
    @Transactional(readOnly = true)
    public TurnoResponse obtenerTurnoNegocio(UUID turnoId) {
        return turnoRepository.findConDetalleByIdAndNegocioId(turnoId, authContext.negocioIdActual())
                .map(this::aResponse)
                .orElseThrow(TurnoService::turnoNoEncontrado);
    }

    /**
     * Alta manual para un cliente de la cartera: nace {@code CONFIRMADO} con el medio de pago
     * informado y dispara el Email 1 (ver decisión en la documentación de la clase).
     *
     * @throws RecursoNoEncontradoException (404) cliente fuera de la cartera, servicio o empleado ajenos
     * @throws ReglaNegocioException        (422) cliente anonimizado, servicio/empleado no válidos
     * @throws SlotNoDisponibleException    (409) horario ocupado
     */
    @Transactional
    public TurnoResponse crearTurnoManual(TurnoManualRequest request) {
        UUID negocioId = authContext.negocioIdActual();
        Negocio negocio = buscarNegocioQueAceptaReservas(negocioId);
        ClienteNegocio vinculo = clienteNegocioRepository.findEnCartera(negocioId, request.clienteId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente no encontrado en la cartera del negocio."));
        Cliente cliente = vinculo.getCliente();
        if (cliente.isAnonimizado()) {
            throw new ReglaNegocioException(CarteraClienteService.CODIGO_CLIENTE_ANONIMIZADO,
                    "El cliente ejerció su derecho de supresión: no se le pueden agendar turnos.");
        }
        Servicio servicio = buscarServicioActivo(negocio, request.servicioId());
        SlotDisponibleResponse slot = resolverSlot(negocio, servicio, request.empleadoId(), request.fecha(),
                request.horaInicio());
        UsuarioNegocio empleado = empleadoDelSlot(negocio, slot);
        liberarBloqueosVencidosQueSolapan(negocio.getId(), slot, request.fecha());

        Turno turno = nuevoTurno(negocio, cliente, empleado, servicio, request.fecha(), slot, EstadoTurno.CONFIRMADO);
        turno.setMontoArs(servicio.getMontoArs());
        turno.setMetodoPago(request.metodoPago());
        turno = guardar(turno);
        notificacionService.enviarConfirmacion(turno);
        log.info("Turno manual {} creado por admin={} negocio={} cliente={}", turno.getCodigoReserva(),
                authContext.usuarioActual().id(), negocioId, cliente.getId());
        return aResponse(turno);
    }

    /**
     * Reasigna el turno a otro prestador del negocio en el mismo día y hora, respetando su
     * disponibilidad real y {@code empleado_servicio}. En modo de duración flexible la
     * {@code horaFin} se recalcula con la duración del nuevo prestador.
     *
     * @throws RecursoNoEncontradoException (404) turno o empleado de otro negocio
     * @throws ReglaNegocioException        (422) estado no reasignable, turno pasado o esperando
     *                                      la decisión del cliente, empleado no habilitado
     * @throws SolicitudInvalidaException   (400) mismo empleado
     * @throws SlotNoDisponibleException    (409) el nuevo prestador no tiene ese horario libre
     */
    @Transactional
    public TurnoResponse reasignarEmpleado(UUID turnoId, ReasignacionEmpleadoRequest request) {
        UUID negocioId = authContext.negocioIdActual();
        Turno turno = turnoRepository.bloquearDeNegocio(turnoId, negocioId).orElseThrow(TurnoService::turnoNoEncontrado);
        if (turno.getEstado() != EstadoTurno.CONFIRMADO && turno.getEstado() != EstadoTurno.PENDIENTE_PAGO) {
            throw new ReglaNegocioException(CODIGO_TURNO_NO_REASIGNABLE,
                    "Solo se pueden reasignar turnos pendientes de pago o confirmados (estado actual: "
                            + turno.getEstado() + ").");
        }
        rechazarSiEsperaDecision(turno);
        if (!ReglasTurno.inicio(turno).isAfter(clock.instant())) {
            throw new ReglaNegocioException(CODIGO_TURNO_NO_REASIGNABLE,
                    "No se puede reasignar un turno cuyo horario ya comenzó.");
        }
        if (turno.getEmpleado().getId().equals(request.empleadoId())) {
            throw new SolicitudInvalidaException(CODIGO_MISMO_EMPLEADO, "El turno ya está asignado a ese empleado.");
        }
        UUID anterior = turno.getEmpleado().getId();
        SlotDisponibleResponse slot = resolverSlot(turno.getNegocio(), turno.getServicio(), request.empleadoId(),
                turno.getFecha(), turno.getHoraInicio());
        UsuarioNegocio nuevoPrestador = empleadoDelSlot(turno.getNegocio(), slot);
        // Antes de modificar el turno: el flush de la liberación no debe volcar el cambio de prestador.
        liberarBloqueosVencidosQueSolapan(turno.getNegocio().getId(), slot, turno.getFecha());
        turno.setEmpleado(nuevoPrestador);
        turno.setHoraFin(slot.horaFin());
        turno = guardar(turno);
        log.info("Turno {} reasignado de {} a {} por admin={}", turno.getCodigoReserva(), anterior, slot.empleadoId(),
                authContext.usuarioActual().id());
        return aResponse(turno);
    }

    @Transactional
    public TurnoResponse marcarEnCursoNegocio(UUID turnoId) {
        return iniciar(bloquearTurnoNegocio(turnoId));
    }

    @Transactional
    public TurnoResponse finalizarNegocio(UUID turnoId) {
        return finalizar(bloquearTurnoNegocio(turnoId));
    }

    // ------------------------------------------------------------------
    // Sistema (LiberacionBloqueosScheduler)
    // ------------------------------------------------------------------

    /**
     * Pasa a {@code CANCELADO} ({@code canceladoPor = SISTEMA_EXPIRACION}) los
     * {@code PENDIENTE_PAGO} con {@code bloqueoExpiraEn < now}, liberando el horario.
     *
     * @return cantidad de turnos liberados
     */
    @Transactional
    public int liberarBloqueosVencidos() {
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        List<Turno> vencidos = turnoRepository.bloquearPendientesVencidos(ahora);
        vencidos.forEach(TurnoService::cancelarPorExpiracion);
        if (!vencidos.isEmpty()) {
            turnoRepository.saveAll(vencidos);
            log.info("Liberados {} turnos PENDIENTE_PAGO con bloqueo vencido", vencidos.size());
        }
        return vencidos.size();
    }

    /**
     * Liberación perezosa (docs/02 §2.4): antes de insertar una reserva, cancela con el MISMO
     * efecto que {@link #liberarBloqueosVencidos()} los {@code PENDIENTE_PAGO} vencidos del mismo
     * negocio y empleado cuyo horario se solapa con el slot elegido. Sin esto, entre el
     * vencimiento y la próxima pasada del scheduler (hasta 60 s) la disponibilidad ya muestra el
     * slot libre pero {@code uk_turnos_slot_activo} / {@code ex_turnos_sin_solapamiento} todavía
     * cuentan el checkout vencido y la reserva recibe un 409 espurio.
     *
     * <p>Corre en la transacción del llamador: se toman con {@code FOR UPDATE} los vencidos de ese
     * empleado y fecha (ver {@link TurnoRepository#bloquearPendientesVencidosDeEmpleadoEnFecha}),
     * se cancelan solo los que se solapan con el slot y se vuelcan con flush ANTES del INSERT, porque Hibernate ejecuta los INSERT antes que los UPDATE del mismo flush
     * y el nuevo turno chocaría con el vencido todavía activo. Los índices de la BD siguen siendo
     * la garantía final ante carreras.
     *
     * <p>Lo usan todos los caminos que ocupan un horario nuevo: {@link #iniciarReserva},
     * {@link #crearTurnoManual}, {@link #reasignarEmpleado} y la reprogramación de
     * {@link CancelacionService}. Se invoca con el slot ya resuelto y todas las validaciones
     * superadas, y ANTES de modificar cualquier otra entidad que se vaya a volcar después.
     *
     * @return cantidad de turnos liberados
     * @throws SlotNoDisponibleException (409) deadlock (40P01) al tomar las filas: el llamador ya
     *                                   tiene filas tomadas (p. ej. el turno a reasignar o
     *                                   reprogramar) y puede cruzarse con otra transacción; se
     *                                   informa igual que un choque detectado por la BD
     */
    int liberarBloqueosVencidosQueSolapan(UUID negocioId, SlotDisponibleResponse slot, LocalDate fecha) {
        List<Turno> vencidos;
        try {
            // El solape se filtra en Java: la consulta no recibe LocalTime (ver el repositorio).
            vencidos = turnoRepository.bloquearPendientesVencidosDeEmpleadoEnFecha(negocioId, slot.empleadoId(), fecha,
                    OffsetDateTime.now(clock)).stream()
                    .filter(t -> seSolapa(t, slot))
                    .toList();
        } catch (RuntimeException ex) {
            if (ReglasTurno.esDeadlock(ex)) {
                log.info("Deadlock al liberar bloqueos vencidos empleado={} {} {}: se informa slot no disponible",
                        slot.empleadoId(), fecha, slot.horaInicio());
                throw new SlotNoDisponibleException();
            }
            throw ex;
        }
        if (vencidos.isEmpty()) {
            return 0;
        }
        vencidos.forEach(TurnoService::cancelarPorExpiracion);
        turnoRepository.saveAllAndFlush(vencidos);
        log.info("Liberación perezosa de {} turnos PENDIENTE_PAGO vencidos negocio={} empleado={} {} {}-{}",
                vencidos.size(), negocioId, slot.empleadoId(), fecha, slot.horaInicio(), slot.horaFin());
        return vencidos.size();
    }

    /**
     * Rangos semiabiertos {@code [inicio, fin)}, igual que {@code ex_turnos_sin_solapamiento}: un
     * turno que termina justo cuando empieza el slot (contiguo) no se solapa.
     */
    private static boolean seSolapa(Turno turno, SlotDisponibleResponse slot) {
        return turno.getHoraInicio().isBefore(slot.horaFin()) && turno.getHoraFin().isAfter(slot.horaInicio());
    }

    /** Único lugar que define el efecto de la expiración del bloqueo (scheduler y liberación perezosa). */
    private static void cancelarPorExpiracion(Turno turno) {
        ReglasTurno.transicionar(turno, EstadoTurno.CANCELADO);
        turno.setCanceladoPor(CanceladoPor.SISTEMA_EXPIRACION);
        turno.setMotivoCancelacion(MOTIVO_EXPIRACION);
    }

    // ------------------------------------------------------------------
    // Compartido con PagoSimuladoService / CancelacionService
    // ------------------------------------------------------------------

    /**
     * Slot libre exacto para reservar. Con {@code empleadoId} valida que sea del negocio, esté
     * activo y habilitado para el servicio; sin él, toma el primer prestador libre a esa hora.
     */
    SlotDisponibleResponse resolverSlot(Negocio negocio, Servicio servicio, UUID empleadoId, LocalDate fecha,
            LocalTime horaInicio) {
        if (empleadoId != null) {
            UsuarioNegocio empleado = buscarUsuarioNegocio(negocio.getId(), empleadoId);
            if (!empleado.isActivo()) {
                throw new ReglaNegocioException(CODIGO_EMPLEADO_INACTIVO, "El empleado elegido no está disponible.");
            }
            if (!empleadoServicioRepository.existeHabilitacion(negocio.getId(), empleadoId, servicio.getId())) {
                throw new ReglaNegocioException(AgendaService.CODIGO_SERVICIO_NO_HABILITADO,
                        "El empleado elegido no presta ese servicio.");
            }
            return agendaService.buscarSlotDisponible(negocio.getId(), servicio.getId(), empleadoId, fecha, horaInicio)
                    .orElseThrow(SlotNoDisponibleException::new);
        }
        return agendaService.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, fecha).slots().stream()
                .filter(s -> s.horaInicio().equals(horaInicio))
                .findFirst()
                .orElseThrow(SlotNoDisponibleException::new);
    }

    /** Turno nuevo sin montos ni pago: el llamador completa {@code montoArs}, pago y bloqueo. */
    Turno nuevoTurno(Negocio negocio, Cliente cliente, UsuarioNegocio empleado, Servicio servicio, LocalDate fecha,
            SlotDisponibleResponse slot, EstadoTurno estadoInicial) {
        Turno turno = new Turno();
        turno.setCodigoReserva(codigoReservaGenerator.generar());
        turno.setNegocio(negocio);
        turno.setCliente(cliente);
        turno.setEmpleado(empleado);
        turno.setServicio(servicio);
        turno.setFecha(fecha);
        turno.setHoraInicio(slot.horaInicio());
        turno.setHoraFin(slot.horaFin());
        turno.setLugar(negocio.getDireccionLocal());
        turno.setEstado(estadoInicial);
        turno.setReembolsado(false);
        return turno;
    }

    /**
     * Inserta/actualiza con flush inmediato y traduce el choque de horario detectado por la BD.
     *
     * @throws SlotNoDisponibleException (409) {@code uk_turnos_slot_activo} / {@code ex_turnos_sin_solapamiento}
     *                                   o deadlock (40P01) entre reservas concurrentes del mismo rango,
     *                                   con cualquier envoltorio de Spring/Hibernate (se inspecciona el
     *                                   SQLSTATE en toda la cadena de causas)
     */
    Turno guardar(Turno turno) {
        try {
            return turnoRepository.saveAndFlush(turno);
        } catch (DataIntegrityViolationException ex) {
            if (ReglasTurno.esViolacionDeSlot(ex)) {
                log.info("Choque de horario detectado por la BD empleado={} {} {}",
                        turno.getEmpleado() != null ? turno.getEmpleado().getId() : null, turno.getFecha(),
                        turno.getHoraInicio());
                throw new SlotNoDisponibleException();
            }
            if (ReglasTurno.esDeadlock(ex)) {
                throw deadlockComoSlotNoDisponible(turno);
            }
            throw ex;
        } catch (RuntimeException ex) {
            // PessimisticLockingFailureException / CannotAcquireLockException, JpaSystemException,
            // PersistenceException sin traducir, etc.: solo el 40P01 se reinterpreta.
            if (ReglasTurno.esDeadlock(ex)) {
                throw deadlockComoSlotNoDisponible(turno);
            }
            throw ex;
        }
    }

    private static SlotNoDisponibleException deadlockComoSlotNoDisponible(Turno turno) {
        log.info("Deadlock entre reservas concurrentes empleado={} {} {}: se informa slot no disponible",
                turno.getEmpleado() != null ? turno.getEmpleado().getId() : null, turno.getFecha(),
                turno.getHoraInicio());
        return new SlotNoDisponibleException();
    }

    /**
     * Negocio existente y HABILITADO (docs/01 §1: uno DESHABILITADO rechaza nuevas reservas).
     *
     * @throws RecursoNoEncontradoException (404) inexistente
     * @throws ReglaNegocioException        (422) deshabilitado
     */
    Negocio buscarNegocioQueAceptaReservas(UUID negocioId) {
        Negocio negocio = negocioRepository.findById(negocioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Negocio no encontrado."));
        validarNegocioOperativo(negocio);
        return negocio;
    }

    static void validarNegocioOperativo(Negocio negocio) {
        if (negocio.getEstado() != EstadoNegocio.HABILITADO) {
            throw new ReglaNegocioException(CODIGO_NEGOCIO_NO_DISPONIBLE,
                    "El negocio no está aceptando reservas en este momento.");
        }
    }

    void rechazarSiEsperaDecision(Turno turno) {
        if (ReglasTurno.esperandoDecisionCliente(turno)) {
            throw new ReglaNegocioException(CODIGO_TURNO_CANCELADO_POR_IMPREVISTO,
                    "El turno fue cancelado por un imprevisto del negocio y espera la decisión del cliente.");
        }
    }

    /**
     * Respuesta para el usuario autenticado. La {@link TurnoMapper.Vista} se deriva del rol del
     * JWT en un único lugar, así toda operación que devuelva un turno (agenda, reasignación,
     * cancelaciones del ADMIN/EMPLEADO en {@link CancelacionService}, pagos) aplica la misma regla.
     * <b>Fail-closed:</b> solo un principal {@code CLIENTE} recibe la vista
     * {@link TurnoMapper.Vista#TITULAR}; ADMIN, EMPLEADO o la ausencia de principal reciben
     * {@link TurnoMapper.Vista#NEGOCIO} (cliente enmascarado en {@code PENDIENTE_PAGO}). Los
     * endpoints de cliente solo exponen turnos del propio titular ({@code findByIdAndClienteId}).
     */
    TurnoResponse aResponse(Turno turno) {
        return TurnoMapper.aResponse(turno, clock.instant(), reservaProperties.politicaReprogramacion(), vistaActual());
    }

    TurnoMapper.Vista vistaActual() {
        boolean esCliente = authContext.usuarioActualOpcional()
                .map(u -> u.tieneRol(RolSistema.CLIENTE))
                .orElse(false);
        return esCliente ? TurnoMapper.Vista.TITULAR : TurnoMapper.Vista.NEGOCIO;
    }

    static RecursoNoEncontradoException turnoNoEncontrado() {
        return new RecursoNoEncontradoException("Turno no encontrado.");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private TurnoResponse iniciar(Turno turno) {
        rechazarSiEsperaDecision(turno);
        if (turno.getEstado() == EstadoTurno.CONFIRMADO && !turno.getFecha().equals(LocalDate.now(clock))) {
            throw new ReglaNegocioException(CODIGO_TURNO_FUERA_DE_FECHA,
                    "Solo se puede iniciar un turno el día en que está agendado (" + turno.getFecha() + ").");
        }
        ReglasTurno.transicionar(turno, EstadoTurno.EN_CURSO);
        Turno guardado = turnoRepository.save(turno);
        log.info("Turno {} EN_CURSO por usuario={}", guardado.getCodigoReserva(), authContext.usuarioActual().id());
        return aResponse(guardado);
    }

    /** @throws TransicionEstadoInvalidaException (422) si no está EN_CURSO */
    private TurnoResponse finalizar(Turno turno) {
        ReglasTurno.transicionar(turno, EstadoTurno.FINALIZADO);
        Turno guardado = turnoRepository.save(turno);
        log.info("Turno {} FINALIZADO por usuario={}", guardado.getCodigoReserva(), authContext.usuarioActual().id());
        return aResponse(guardado);
    }

    /** Turno del negocio Y del prestador autenticado (el de un compañero responde 404). */
    private Turno bloquearTurnoPropio(UUID turnoId) {
        Turno turno = bloquearTurnoNegocio(turnoId);
        if (!turno.getEmpleado().getId().equals(authContext.usuarioActual().id())) {
            throw turnoNoEncontrado();
        }
        return turno;
    }

    private Turno bloquearTurnoNegocio(UUID turnoId) {
        return turnoRepository.bloquearDeNegocio(turnoId, authContext.negocioIdActual())
                .orElseThrow(TurnoService::turnoNoEncontrado);
    }

    private Servicio buscarServicioActivo(Negocio negocio, UUID servicioId) {
        Servicio servicio = servicioRepository.findByIdAndNegocioId(servicioId, negocio.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Servicio no encontrado."));
        if (!servicio.isActivo()) {
            throw new ReglaNegocioException(AgendaService.CODIGO_SERVICIO_INACTIVO,
                    "El servicio no está disponible para reservas.");
        }
        return servicio;
    }

    private UsuarioNegocio buscarUsuarioNegocio(UUID negocioId, UUID empleadoId) {
        return usuarioNegocioRepository.findByIdAndNegocioId(empleadoId, negocioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado."));
    }

    UsuarioNegocio empleadoDelSlot(Negocio negocio, SlotDisponibleResponse slot) {
        return usuarioNegocioRepository.findByIdAndNegocioId(slot.empleadoId(), negocio.getId())
                .orElseThrow(SlotNoDisponibleException::new);
    }

    /** Rango de fechas de consulta: por defecto desde hoy; máximo {@value #RANGO_MAXIMO_DIAS} días. */
    Rango rango(LocalDate fecha, LocalDate desde, LocalDate hasta, int diasPorDefecto) {
        if (fecha != null) {
            return new Rango(fecha, fecha);
        }
        LocalDate inicio = desde != null ? desde : LocalDate.now(clock);
        LocalDate fin = hasta != null ? hasta : inicio.plusDays(diasPorDefecto);
        if (fin.isBefore(inicio)) {
            throw new SolicitudInvalidaException(CODIGO_RANGO_FECHAS_INVALIDO,
                    "La fecha 'hasta' no puede ser anterior a 'desde'.");
        }
        if (ChronoUnit.DAYS.between(inicio, fin) + 1 > RANGO_MAXIMO_DIAS) {
            throw new SolicitudInvalidaException(CODIGO_RANGO_FECHAS_INVALIDO,
                    "El rango de fechas no puede superar los " + RANGO_MAXIMO_DIAS + " días.");
        }
        return new Rango(inicio, fin);
    }

    record Rango(LocalDate desde, LocalDate hasta) {
    }
}
