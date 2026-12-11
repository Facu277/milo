package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.milo.config.ReservaProperties;
import com.milo.config.security.AuthContext;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.AgendaEmpleado;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.agenda.DisponibilidadResponse;
import com.milo.dto.agenda.SlotDisponibleResponse;
import com.milo.dto.turno.ReasignacionEmpleadoRequest;
import com.milo.dto.turno.ReservaRequest;
import com.milo.dto.turno.TurnoManualRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.MiloException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SlotNoDisponibleException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.exception.TransicionEstadoInvalidaException;
import com.milo.repository.AgendaEmpleadoRepository;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.ClienteRepository;
import com.milo.repository.EmpleadoServicioRepository;
import com.milo.repository.NegocioRepository;
import com.milo.repository.ServicioRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;

@ExtendWith(MockitoExtension.class)
class TurnoServiceTest {

    /** Jueves 10/12/2026 10:00 (Argentina). */
    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);
    private static final LocalDate MANIANA = HOY.plusDays(1);
    private static final Clock CLOCK = Fixtures.clockEn(HOY, LocalTime.of(10, 0));
    private static final OffsetDateTime AHORA = OffsetDateTime.now(CLOCK);
    private static final String CODIGO = "TRN-ABC234";

    @Mock private TurnoRepository turnoRepository;
    @Mock private NegocioRepository negocioRepository;
    @Mock private ServicioRepository servicioRepository;
    @Mock private UsuarioNegocioRepository usuarioNegocioRepository;
    @Mock private EmpleadoServicioRepository empleadoServicioRepository;
    @Mock private ClienteRepository clienteRepository;
    @Mock private ClienteNegocioRepository clienteNegocioRepository;
    @Mock private AgendaService agendaService;
    @Mock private NotificacionSimuladaService notificacionService;
    @Mock private CodigoReservaGenerator codigoReservaGenerator;
    @Mock private AuthContext authContext;

    private final ReservaProperties props = new ReservaProperties(10, 48, 3);
    private TurnoService service;

    private Negocio negocio;
    private Servicio servicio;
    private UsuarioNegocio sofia;
    private UsuarioNegocio camila;
    private UsuarioNegocio admin;
    private Cliente cliente;

    @BeforeEach
    void setUp() {
        service = nuevoService(agendaService);
        negocio = Fixtures.negocio(true);
        servicio = Fixtures.servicio(negocio, "Limpieza Facial Profunda", 60);
        servicio.setMontoArs(new BigDecimal("28500.00"));
        sofia = Fixtures.usuario(negocio, "Sofia Mendez", RolSistema.EMPLEADO);
        camila = Fixtures.usuario(negocio, "Camila Rojas", RolSistema.EMPLEADO);
        admin = Fixtures.usuario(negocio, "Lucia Fernandez", RolSistema.ADMIN);
        cliente = Fixtures.cliente("Juan Perez", false);
        lenient().when(codigoReservaGenerator.generar()).thenReturn(CODIGO);
        lenient().when(turnoRepository.saveAndFlush(any(Turno.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(turnoRepository.save(any(Turno.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private TurnoService nuevoService(AgendaService agenda) {
        return new TurnoService(turnoRepository, negocioRepository, servicioRepository, usuarioNegocioRepository,
                empleadoServicioRepository, clienteRepository, clienteNegocioRepository, agenda, notificacionService,
                codigoReservaGenerator, props, authContext, CLOCK);
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    /** Igual que el AuthContext real: usuarioActual() y usuarioActualOpcional() devuelven el mismo principal. */
    private void autenticarCliente() {
        UsuarioAutenticado principal = new UsuarioAutenticado(cliente.getId(), cliente.getEmail(), RolSistema.CLIENTE,
                null);
        lenient().when(authContext.usuarioActual()).thenReturn(principal);
        lenient().when(authContext.usuarioActualOpcional()).thenReturn(Optional.of(principal));
    }

    private void autenticar(UsuarioNegocio u) {
        lenient().when(authContext.usuarioActual()).thenReturn(Fixtures.autenticado(u));
        lenient().when(authContext.usuarioActualOpcional()).thenReturn(Optional.of(Fixtures.autenticado(u)));
        lenient().when(authContext.negocioIdActual()).thenReturn(u.getNegocio().getId());
    }

    private void stubReservaBase() {
        autenticarCliente();
        when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.of(cliente));
        when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
        when(servicioRepository.findByIdAndNegocioId(servicio.getId(), negocio.getId())).thenReturn(Optional.of(servicio));
    }

    private void stubEmpleadoHabilitado(UsuarioNegocio empleado) {
        when(usuarioNegocioRepository.findByIdAndNegocioId(empleado.getId(), negocio.getId()))
                .thenReturn(Optional.of(empleado));
        when(empleadoServicioRepository.existeHabilitacion(negocio.getId(), empleado.getId(), servicio.getId()))
                .thenReturn(true);
    }

    private SlotDisponibleResponse slot(UsuarioNegocio empleado, String inicio, String fin) {
        LocalTime i = LocalTime.parse(inicio);
        LocalTime f = LocalTime.parse(fin);
        return new SlotDisponibleResponse(empleado.getId(), empleado.getNombreCompleto(), i, f,
                (f.toSecondOfDay() - i.toSecondOfDay()) / 60);
    }

    private ReservaRequest reserva(UUID empleadoId, String hora) {
        return new ReservaRequest(negocio.getId(), servicio.getId(), empleadoId, MANIANA, LocalTime.parse(hora));
    }

    private Turno turnoDe(UsuarioNegocio empleado, LocalDate fecha, EstadoTurno estado) {
        Turno t = Fixtures.turno(negocio, empleado, servicio, fecha, "10:00", "11:00", estado);
        t.setCliente(cliente);
        return t;
    }

    /** Checkout de otro cliente en MANIANA cuyo bloqueo venció hace 1 s (el scheduler todavía no corrió). */
    private Turno pendienteVencido(UsuarioNegocio empleado, String inicio, String fin) {
        Turno t = Fixtures.turno(negocio, empleado, servicio, MANIANA, inicio, fin, EstadoTurno.PENDIENTE_PAGO);
        t.setCliente(Fixtures.cliente("Florencia Gomez", false));
        t.setBloqueoExpiraEn(AHORA.minusSeconds(1));
        return t;
    }

    /** Mismo estado final que deja LiberacionBloqueosScheduler. */
    private static void assertExpiradoPorSistema(Turno t) {
        assertThat(t.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
        assertThat(t.getCanceladoPor()).isEqualTo(CanceladoPor.SISTEMA_EXPIRACION);
        assertThat(t.getMotivoCancelacion()).isEqualTo(TurnoService.MOTIVO_EXPIRACION);
        assertThat(t.isReembolsado()).isFalse();
    }

    private void verificarSinEscrituras() {
        verify(turnoRepository, never()).save(any());
        verify(turnoRepository, never()).saveAndFlush(any());
        verify(turnoRepository, never()).saveAll(any());
        verify(turnoRepository, never()).saveAllAndFlush(any());
        verifyNoInteractions(notificacionService);
    }

    // ------------------------------------------------------------------
    // Reserva del cliente
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("iniciarReserva")
    class IniciarReserva {

        @Test
        void debeRechazarConflictoSiElClienteYaTieneElMaximoDeCheckoutsAbiertos() {
            autenticarCliente();
            when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.of(cliente));
            when(turnoRepository.contarPendientesVigentesDeCliente(cliente.getId(), AHORA)).thenReturn(3L);

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(ConflictoException.class)
                    .satisfies(e -> assertThat(((ConflictoException) e).getCodigo())
                            .isEqualTo("LIMITE_RESERVAS_PENDIENTES"));
            verify(turnoRepository, never()).saveAndFlush(any());
            verifyNoInteractions(agendaService);
        }

        @Test
        void debePermitirReservarConUnCheckoutMenosQueElMaximo() {
            stubReservaBase();
            stubEmpleadoHabilitado(sofia);
            when(turnoRepository.contarPendientesVigentesDeCliente(cliente.getId(), AHORA)).thenReturn(2L);
            when(agendaService.buscarSlotDisponible(negocio.getId(), servicio.getId(), sofia.getId(), MANIANA,
                    LocalTime.of(10, 0))).thenReturn(Optional.of(slot(sofia, "10:00", "11:00")));

            assertThat(service.iniciarReserva(reserva(sofia.getId(), "10:00")).estado())
                    .isEqualTo(EstadoTurno.PENDIENTE_PAGO);
        }

        @Test
        void debeCrearTurnoPendientePagoConBloqueoDeExactamente10Minutos() {
            stubReservaBase();
            stubEmpleadoHabilitado(sofia);
            when(agendaService.buscarSlotDisponible(negocio.getId(), servicio.getId(), sofia.getId(), MANIANA,
                    LocalTime.of(10, 0))).thenReturn(Optional.of(slot(sofia, "10:00", "11:00")));

            TurnoResponse r = service.iniciarReserva(reserva(sofia.getId(), "10:00"));

            ArgumentCaptor<Turno> captor = ArgumentCaptor.forClass(Turno.class);
            verify(turnoRepository).saveAndFlush(captor.capture());
            Turno t = captor.getValue();
            assertThat(t.getEstado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            assertThat(t.getBloqueoExpiraEn()).isEqualTo(AHORA.plusMinutes(10));
            assertThat(t.getBloqueoExpiraEn().toInstant()).isEqualTo(CLOCK.instant().plusSeconds(600));
            assertThat(t.getCodigoReserva()).isEqualTo(CODIGO);
            assertThat(t.getNegocio()).isSameAs(negocio);
            assertThat(t.getCliente()).isSameAs(cliente);
            assertThat(t.getEmpleado()).isSameAs(sofia);
            assertThat(t.getServicio()).isSameAs(servicio);
            assertThat(t.getFecha()).isEqualTo(MANIANA);
            assertThat(t.getHoraInicio()).isEqualTo(LocalTime.of(10, 0));
            assertThat(t.getHoraFin()).isEqualTo(LocalTime.of(11, 0));
            assertThat(t.getLugar()).isEqualTo(negocio.getDireccionLocal());
            assertThat(t.getMontoArs()).isEqualByComparingTo("28500.00");
            assertThat(t.isReembolsado()).isFalse();
            assertThat(t.getCanceladoPor()).isNull();
            assertThat(r.estado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            assertThat(r.bloqueoExpiraEn()).isEqualTo(AHORA.plusMinutes(10));
            assertThat(r.cancelable()).isTrue();
            assertThat(r.reprogramable()).isFalse();
            verifyNoInteractions(notificacionService);
        }

        @Test
        void metodoPagoYComprobanteQuedanNulosAlCrear() {
            stubReservaBase();
            stubEmpleadoHabilitado(sofia);
            when(agendaService.buscarSlotDisponible(any(), any(), any(), any(), any()))
                    .thenReturn(Optional.of(slot(sofia, "10:00", "11:00")));

            TurnoResponse r = service.iniciarReserva(reserva(sofia.getId(), "10:00"));

            assertThat(r.metodoPago()).isNull();
            assertThat(r.comprobanteUrl()).isNull();
        }

        @Test
        void conCualquierEmpleadoTomaElPrimerPrestadorLibreEnEseHorario() {
            stubReservaBase();
            DisponibilidadResponse disp = new DisponibilidadResponse(negocio.getId(), servicio.getId(),
                    servicio.getNombre(), MANIANA, List.of(
                            slot(camila, "09:00", "10:00"),
                            slot(camila, "10:00", "11:00"),
                            slot(sofia, "10:00", "11:00")));
            when(agendaService.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, MANIANA)).thenReturn(disp);
            when(usuarioNegocioRepository.findByIdAndNegocioId(camila.getId(), negocio.getId()))
                    .thenReturn(Optional.of(camila));

            TurnoResponse r = service.iniciarReserva(reserva(null, "10:00"));

            assertThat(r.empleadoId()).isEqualTo(camila.getId());
            assertThat(r.horaInicio()).isEqualTo(LocalTime.of(10, 0));
            verify(empleadoServicioRepository, never()).existeHabilitacion(any(), any(), any());
        }

        @Test
        void conCualquierEmpleadoSinNadieLibreEnEseHorarioLanzaSlotNoDisponible() {
            stubReservaBase();
            when(agendaService.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, MANIANA))
                    .thenReturn(new DisponibilidadResponse(negocio.getId(), servicio.getId(), servicio.getNombre(),
                            MANIANA, List.of(slot(sofia, "09:00", "10:00"))));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(null, "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
            verificarSinEscrituras();
        }

        @Test
        void rechazaPorSuperposicionCuandoLaAgendaNoTieneElSlotLibre() {
            stubReservaBase();
            stubEmpleadoHabilitado(sofia);
            when(agendaService.buscarSlotDisponible(any(), any(), any(), any(), any())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(SlotNoDisponibleException.CODIGO);
            verificarSinEscrituras();
        }

        @Test
        void negocioDeshabilitadoRechazaLaReservaSinEscrituras() {
            autenticarCliente();
            when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.of(cliente));
            negocio.setEstado(EstadoNegocio.DESHABILITADO);
            negocio.setMotivoSuspension("Documentación pendiente");
            when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(TurnoService.CODIGO_NEGOCIO_NO_DISPONIBLE);
            verifyNoInteractions(agendaService, servicioRepository);
            verificarSinEscrituras();
        }

        @Test
        void negocioInexistenteResponde404() {
            autenticarCliente();
            when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.of(cliente));
            when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEscrituras();
        }

        @Test
        void tomaElLockDelClienteAntesDeContarSusCheckoutsAbiertos() {
            autenticarCliente();
            when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.of(cliente));
            when(turnoRepository.contarPendientesVigentesDeCliente(cliente.getId(), AHORA)).thenReturn(3L);

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(ConflictoException.class);

            // N5: sin el FOR UPDATE previo, checkouts concurrentes del mismo cliente verían el mismo
            // conteo y superarían el máximo (ver LimitePendientesConcurrenteIT).
            org.mockito.InOrder orden = org.mockito.Mockito.inOrder(clienteRepository, turnoRepository);
            orden.verify(clienteRepository).bloquearPorId(cliente.getId());
            orden.verify(turnoRepository).contarPendientesVigentesDeCliente(cliente.getId(), AHORA);
            verify(clienteRepository, never()).findByIdAndAnonimizadoFalse(any());
        }

        @Test
        void clienteAnonimizadoBloqueadoResponde404SinContarNiEscribir() {
            autenticarCliente();
            cliente.setAnonimizado(true);
            when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.of(cliente));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(turnoRepository, never()).contarPendientesVigentesDeCliente(any(), any());
            verifyNoInteractions(negocioRepository);
            verificarSinEscrituras();
        }

        @Test
        void clienteAnonimizadoOInexistenteResponde404() {
            autenticarCliente();
            when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verifyNoInteractions(negocioRepository);
            verificarSinEscrituras();
        }

        @Test
        void servicioDeOtroNegocioResponde404() {
            autenticarCliente();
            when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.of(cliente));
            when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
            when(servicioRepository.findByIdAndNegocioId(servicio.getId(), negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEscrituras();
        }

        @Test
        void servicioInactivoRechazaLaReserva() {
            stubReservaBase();
            servicio.setActivo(false);

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(AgendaService.CODIGO_SERVICIO_INACTIVO);
            verificarSinEscrituras();
        }

        @Test
        void empleadoDeOtroNegocioResponde404SinEscrituras() {
            stubReservaBase();
            UsuarioNegocio ajeno = Fixtures.usuario(Fixtures.negocio(false), "Lucas Sosa", RolSistema.EMPLEADO);
            when(usuarioNegocioRepository.findByIdAndNegocioId(ajeno.getId(), negocio.getId()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.iniciarReserva(reserva(ajeno.getId(), "10:00")))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verifyNoInteractions(agendaService);
            verificarSinEscrituras();
        }

        @Test
        void empleadoInactivoRechazaLaReserva() {
            stubReservaBase();
            sofia.setActivo(false);
            when(usuarioNegocioRepository.findByIdAndNegocioId(sofia.getId(), negocio.getId()))
                    .thenReturn(Optional.of(sofia));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(TurnoService.CODIGO_EMPLEADO_INACTIVO);
            verificarSinEscrituras();
        }

        @Test
        void parEmpleadoServicioNoHabilitadoRechazaLaReserva() {
            stubReservaBase();
            when(usuarioNegocioRepository.findByIdAndNegocioId(camila.getId(), negocio.getId()))
                    .thenReturn(Optional.of(camila));
            when(empleadoServicioRepository.existeHabilitacion(negocio.getId(), camila.getId(), servicio.getId()))
                    .thenReturn(false);

            assertThatThrownBy(() -> service.iniciarReserva(reserva(camila.getId(), "10:00")))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(AgendaService.CODIGO_SERVICIO_NO_HABILITADO);
            verifyNoInteractions(agendaService);
            verificarSinEscrituras();
        }
    }

    // ------------------------------------------------------------------
    // Liberación perezosa de bloqueos vencidos al reservar
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("iniciarReserva: liberación perezosa de checkouts vencidos")
    class LiberacionPerezosa {

        private void stubReservaConSofia(String inicio, String fin) {
            stubReservaBase();
            stubEmpleadoHabilitado(sofia);
            when(agendaService.buscarSlotDisponible(negocio.getId(), servicio.getId(), sofia.getId(), MANIANA,
                    LocalTime.parse(inicio))).thenReturn(Optional.of(slot(sofia, inicio, fin)));
        }

        @Test
        void checkoutVencidoDelMismoSlotSeLiberaComoElSchedulerYLaReservaProspera() {
            stubReservaConSofia("10:00", "11:00");
            Turno vencido = pendienteVencido(sofia, "10:00", "11:00");
            when(turnoRepository.bloquearPendientesVencidosDeEmpleadoEnFecha(negocio.getId(), sofia.getId(), MANIANA, AHORA))
                    .thenReturn(List.of(vencido));

            TurnoResponse r = service.iniciarReserva(reserva(sofia.getId(), "10:00"));

            // Mismo estado final que LiberacionBloqueosScheduler.
            assertThat(vencido.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(vencido.getCanceladoPor()).isEqualTo(CanceladoPor.SISTEMA_EXPIRACION);
            assertThat(vencido.getMotivoCancelacion()).isEqualTo(TurnoService.MOTIVO_EXPIRACION);
            assertThat(vencido.isReembolsado()).isFalse();
            assertThat(vencido.getMetodoPago()).isNull();
            // El UPDATE del vencido se vuelca ANTES del INSERT del nuevo turno.
            InOrder orden = inOrder(turnoRepository);
            orden.verify(turnoRepository).saveAllAndFlush(List.of(vencido));
            orden.verify(turnoRepository).saveAndFlush(any(Turno.class));
            assertThat(r.estado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            assertThat(r.empleadoId()).isEqualTo(sofia.getId());
            assertThat(r.bloqueoExpiraEn()).isEqualTo(AHORA.plusMinutes(10));
            // Igual que el scheduler: la expiración no notifica.
            verifyNoInteractions(notificacionService);
        }

        @Test
        void consultaConElInstanteDelClockElNegocioElEmpleadoYLaFechaDelSlot() {
            stubReservaConSofia("10:10", "11:10");

            service.iniciarReserva(reserva(sofia.getId(), "10:10"));

            ArgumentCaptor<OffsetDateTime> ahora = ArgumentCaptor.forClass(OffsetDateTime.class);
            verify(turnoRepository).bloquearPendientesVencidosDeEmpleadoEnFecha(eq(negocio.getId()),
                    eq(sofia.getId()), eq(MANIANA), ahora.capture());
            assertThat(ahora.getValue().toInstant()).isEqualTo(CLOCK.instant());
        }

        @Test
        void soloCancelaLosVencidosQueSeSolapanConElSlotConRangosSemiabiertos() {
            // Slot nuevo 10:10-11:10. Mismo criterio '[)' que ex_turnos_sin_solapamiento.
            stubReservaConSofia("10:10", "11:10");
            Turno contiguoAntes = pendienteVencido(sofia, "09:10", "10:10");
            Turno parcial = pendienteVencido(sofia, "10:00", "11:00");
            Turno contenido = pendienteVencido(sofia, "10:30", "10:50");
            Turno contiguoDespues = pendienteVencido(sofia, "11:10", "12:10");
            Turno lejano = pendienteVencido(sofia, "15:00", "16:00");
            when(turnoRepository.bloquearPendientesVencidosDeEmpleadoEnFecha(negocio.getId(), sofia.getId(), MANIANA,
                    AHORA)).thenReturn(List.of(contiguoAntes, parcial, contenido, contiguoDespues, lejano));

            service.iniciarReserva(reserva(sofia.getId(), "10:10"));

            assertExpiradoPorSistema(parcial);
            assertExpiradoPorSistema(contenido);
            for (Turno intacto : List.of(contiguoAntes, contiguoDespues, lejano)) {
                assertThat(intacto.getEstado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
                assertThat(intacto.getCanceladoPor()).isNull();
                assertThat(intacto.getMotivoCancelacion()).isNull();
            }
            verify(turnoRepository).saveAllAndFlush(List.of(parcial, contenido));
        }

        @Test
        void vencidosDelEmpleadoQueNoSeSolapanNoProvocanEscrituras() {
            stubReservaConSofia("10:00", "11:00");
            Turno lejano = pendienteVencido(sofia, "15:00", "16:00");
            when(turnoRepository.bloquearPendientesVencidosDeEmpleadoEnFecha(negocio.getId(), sofia.getId(), MANIANA,
                    AHORA)).thenReturn(List.of(lejano));

            service.iniciarReserva(reserva(sofia.getId(), "10:00"));

            assertThat(lejano.getEstado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            verify(turnoRepository, never()).saveAllAndFlush(any());
        }

        @Test
        void sinVencidosNoActualizaNadaYReservaNormalmente() {
            stubReservaConSofia("10:00", "11:00");

            assertThat(service.iniciarReserva(reserva(sofia.getId(), "10:00")).estado())
                    .isEqualTo(EstadoTurno.PENDIENTE_PAGO);

            verify(turnoRepository, never()).saveAllAndFlush(any());
            verify(turnoRepository, never()).saveAll(any());
        }

        @Test
        void bloqueoNoVencidoNoSeLiberaYLaBdSigueRespondiendo409() {
            // Un checkout vigente no lo devuelve la consulta (bloqueoExpiraEn >= ahora): el INSERT
            // choca con uk_turnos_slot_activo como antes.
            stubReservaConSofia("10:00", "11:00");
            when(turnoRepository.saveAndFlush(any())).thenThrow(ReglasTurnoTest.violacion("23505",
                    "duplicate key value violates unique constraint \"uk_turnos_slot_activo\""));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);

            verify(turnoRepository).bloquearPendientesVencidosDeEmpleadoEnFecha(any(), any(), any(), any());
            verify(turnoRepository, never()).saveAllAndFlush(any());
            verifyNoInteractions(notificacionService);
        }

        @Test
        void soloBuscaVencidosDelEmpleadoDelSlotNuncaDeOtroPrestador() {
            // Camila tiene un checkout vencido superpuesto, pero la reserva es con Sofía.
            stubReservaConSofia("10:00", "11:00");

            service.iniciarReserva(reserva(sofia.getId(), "10:00"));

            verify(turnoRepository).bloquearPendientesVencidosDeEmpleadoEnFecha(eq(negocio.getId()),
                    eq(sofia.getId()), any(), any());
            verify(turnoRepository, never()).bloquearPendientesVencidosDeEmpleadoEnFecha(any(),
                    eq(camila.getId()), any(), any());
            verify(turnoRepository, never()).saveAllAndFlush(any());
        }

        @Test
        void conCualquierEmpleadoLiberaSoloEnLaAgendaDelPrestadorAsignado() {
            stubReservaBase();
            when(agendaService.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, MANIANA))
                    .thenReturn(new DisponibilidadResponse(negocio.getId(), servicio.getId(), servicio.getNombre(),
                            MANIANA, List.of(slot(camila, "10:00", "11:00"))));
            when(usuarioNegocioRepository.findByIdAndNegocioId(camila.getId(), negocio.getId()))
                    .thenReturn(Optional.of(camila));
            Turno vencidoCamila = pendienteVencido(camila, "10:00", "11:00");
            when(turnoRepository.bloquearPendientesVencidosDeEmpleadoEnFecha(negocio.getId(), camila.getId(), MANIANA, AHORA))
                    .thenReturn(List.of(vencidoCamila));

            TurnoResponse r = service.iniciarReserva(reserva(null, "10:00"));

            assertThat(r.empleadoId()).isEqualTo(camila.getId());
            assertThat(vencidoCamila.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            verify(turnoRepository, never()).bloquearPendientesVencidosDeEmpleadoEnFecha(any(), eq(sofia.getId()),
                    any(), any());
        }

        @Test
        void siLaValidacionPreviaFallaNoLiberaNada() {
            stubReservaBase();
            stubEmpleadoHabilitado(sofia);
            when(agendaService.buscarSlotDisponible(any(), any(), any(), any(), any())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);

            verify(turnoRepository, never()).bloquearPendientesVencidosDeEmpleadoEnFecha(any(), any(), any(), any());
            verificarSinEscrituras();
        }

        @Test
        void deadlockAlTomarLosVencidosSeInformaComoSlotNoDisponibleSinEscrituras() {
            stubReservaConSofia("10:00", "11:00");
            when(turnoRepository.bloquearPendientesVencidosDeEmpleadoEnFecha(any(), any(), any(), any()))
                    .thenThrow(new PessimisticLockingFailureException("deadlock",
                            new SQLException("deadlock detected", "40P01")));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
            verificarSinEscrituras();
        }

        @Test
        void otroErrorAlTomarLosVencidosNoSeEnmascara() {
            stubReservaConSofia("10:00", "11:00");
            PessimisticLockingFailureException original = new PessimisticLockingFailureException("timeout",
                    new SQLException("lock not available", "55P03"));
            when(turnoRepository.bloquearPendientesVencidosDeEmpleadoEnFecha(any(), any(), any(), any()))
                    .thenThrow(original);

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00"))).isSameAs(original);
            verificarSinEscrituras();
        }

        @Test
        void laReservaNoUsaLaConsultaGlobalDelScheduler() {
            stubReservaConSofia("10:00", "11:00");

            service.iniciarReserva(reserva(sofia.getId(), "10:00"));

            verify(turnoRepository, never()).bloquearPendientesVencidos(any());
        }
    }

    // ------------------------------------------------------------------
    // Traducción de violaciones de BD
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Choques detectados por la BD")
    class ViolacionesDeBd {

        @BeforeEach
        void stubs() {
            stubReservaBase();
            stubEmpleadoHabilitado(sofia);
            when(agendaService.buscarSlotDisponible(any(), any(), any(), any(), any()))
                    .thenReturn(Optional.of(slot(sofia, "10:00", "11:00")));
        }

        @Test
        void unicoDelSlotActivo23505SeTraduceASlotNoDisponible() {
            when(turnoRepository.saveAndFlush(any())).thenThrow(ReglasTurnoTest.violacion("23505",
                    "duplicate key value violates unique constraint \"uk_turnos_slot_activo\""));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
        }

        @Test
        void exclusionConstraint23P01SeTraduceASlotNoDisponible() {
            when(turnoRepository.saveAndFlush(any())).thenThrow(ReglasTurnoTest.violacion("23P01",
                    "conflicting key value violates exclusion constraint \"ex_turnos_sin_solapamiento\""));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
        }

        @Test
        void deadlock40P01SeTraduceASlotNoDisponible() {
            when(turnoRepository.saveAndFlush(any())).thenThrow(new PessimisticLockingFailureException("deadlock",
                    new SQLException("deadlock detected", "40P01")));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
        }

        @Test
        void deadlock40P01EnvueltoEnDataIntegrityViolationSeTraduceASlotNoDisponible() {
            when(turnoRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException(
                    "could not execute statement", new SQLException("ERROR: deadlock detected", "40P01")));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
        }

        @Test
        void deadlock40P01EnGetNextExceptionDeUnLoteJdbcSeTraduceASlotNoDisponible() {
            java.sql.BatchUpdateException lote = new java.sql.BatchUpdateException(
                    "Batch entry 0 insert into turnos ... was aborted", null, new int[0]);
            lote.setNextException(new SQLException("ERROR: deadlock detected", "40P01"));
            when(turnoRepository.saveAndFlush(any())).thenThrow(new org.springframework.orm.jpa.JpaSystemException(
                    new RuntimeException("flush", lote)));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
        }

        @Test
        void deadlock40P01EnGetNextExceptionDentroDeDataIntegrityViolationSeTraduceASlotNoDisponible() {
            SQLException externa = new SQLException("Batch entry 0 was aborted", "23000");
            externa.setNextException(new SQLException("ERROR: deadlock detected", "40P01"));
            when(turnoRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("batch", externa));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
        }

        @Test
        void deadlock40P01EnJdbcExceptionDeHibernateSeTraduceASlotNoDisponible() {
            when(turnoRepository.saveAndFlush(any())).thenThrow(new org.hibernate.exception.LockAcquisitionException(
                    "could not execute statement", new SQLException("ERROR: deadlock detected", "40P01")));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
        }

        @Test
        void deadlockInformadoSoloPorElSqlStateDeJdbcExceptionSeTraduceASlotNoDisponible() {
            // El SQLException interno no trae SQLSTATE: solo lo expone JDBCException#getSQLState().
            org.hibernate.JDBCException jdbc = new org.hibernate.JDBCException("could not execute statement",
                    new SQLException("deadlock")) {
                @Override
                public String getSQLState() {
                    return "40P01";
                }
            };
            when(turnoRepository.saveAndFlush(any())).thenThrow(new jakarta.persistence.PersistenceException(jdbc));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
        }

        @Test
        void jdbcExceptionConOtroSqlStateNoSeEnmascara() {
            org.hibernate.JDBCException original = new org.hibernate.JDBCException("lock timeout",
                    new SQLException("canceling statement due to lock timeout", "55P03"));
            when(turnoRepository.saveAndFlush(any())).thenThrow(original);

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00"))).isSameAs(original);
        }

        @Test
        void deadlockNoGuardaNiNotifica() {
            when(turnoRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("x",
                    new SQLException("deadlock detected", "40P01")));

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
            verify(turnoRepository, never()).save(any());
            verifyNoInteractions(notificacionService);
        }

        @Test
        void otraViolacionDeIntegridadNoSeEnmascara() {
            DataIntegrityViolationException original = ReglasTurnoTest.violacion("23505",
                    "duplicate key value violates unique constraint \"uk_turnos_codigo_reserva\"");
            when(turnoRepository.saveAndFlush(any())).thenThrow(original);

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00"))).isSameAs(original);
        }

        @Test
        void otroErrorDeLockNoSeEnmascara() {
            PessimisticLockingFailureException original = new PessimisticLockingFailureException("timeout",
                    new SQLException("lock not available", "55P03"));
            when(turnoRepository.saveAndFlush(any())).thenThrow(original);

            assertThatThrownBy(() -> service.iniciarReserva(reserva(sofia.getId(), "10:00"))).isSameAs(original);
        }
    }

    // ------------------------------------------------------------------
    // Duración dual con AgendaService real
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("horaFin según la regla de duración dual (AgendaService real)")
    class DuracionDual {

        @Mock private AgendaEmpleadoRepository agendaRepository;
        @Mock private NegocioService negocioService;

        private TurnoService conAgendaReal(Negocio n, Integer duracionServicio, Integer duracionPersonalizada) {
            negocio = n;
            servicio = Fixtures.servicio(n, "Corte Clasico + Barba", duracionServicio);
            sofia = Fixtures.usuario(n, "Lucas Sosa", RolSistema.EMPLEADO);
            AgendaEmpleado franja = Fixtures.franja(n, sofia, servicio, MANIANA.getDayOfWeek().getValue(),
                    "09:00", "13:00", 10, duracionPersonalizada);
            stubReservaBase();
            stubEmpleadoHabilitado(sofia);
            when(negocioService.buscarHabilitado(n.getId())).thenReturn(n);
            when(servicioRepository.findByIdAndNegocioIdAndActivoTrue(servicio.getId(), n.getId()))
                    .thenReturn(Optional.of(servicio));
            when(usuarioNegocioRepository.findPrestadoresActivos(n.getId(), servicio.getId())).thenReturn(List.of(sofia));
            when(agendaRepository.findAplicables(eq(n.getId()), anyCollection(), eq(servicio.getId()),
                    eq(MANIANA.getDayOfWeek().getValue()))).thenReturn(List.of(franja));
            lenient().when(turnoRepository.findBloqueantes(eq(n.getId()), anyCollection(), eq(MANIANA), any()))
                    .thenReturn(List.of());
            AgendaService agenda = new AgendaService(agendaRepository, empleadoServicioRepository, servicioRepository,
                    usuarioNegocioRepository, negocioRepository, turnoRepository, negocioService, authContext, CLOCK);
            return nuevoService(agenda);
        }

        @Test
        void duracionDefinidaPorAdminUsaLaDuracionDelServicio() {
            TurnoService s = conAgendaReal(Fixtures.negocio(true), 60, 40);

            TurnoResponse r = s.iniciarReserva(reserva(sofia.getId(), "09:00"));

            assertThat(r.horaInicio()).isEqualTo(LocalTime.of(9, 0));
            assertThat(r.horaFin()).isEqualTo(LocalTime.of(10, 0));
        }

        @Test
        void duracionFlexibleUsaLaDuracionPersonalizadaDeLaAgenda() {
            TurnoService s = conAgendaReal(Fixtures.negocio(false), 60, 40);

            TurnoResponse r = s.iniciarReserva(reserva(sofia.getId(), "09:00"));

            assertThat(r.horaFin()).isEqualTo(LocalTime.of(9, 40));
        }

        @Test
        void duracionFlexibleRespetaElIntervaloEntreSlots() {
            TurnoService s = conAgendaReal(Fixtures.negocio(false), 60, 40);

            TurnoResponse r = s.iniciarReserva(reserva(sofia.getId(), "09:50"));

            assertThat(r.horaInicio()).isEqualTo(LocalTime.of(9, 50));
            assertThat(r.horaFin()).isEqualTo(LocalTime.of(10, 30));
        }

        @Test
        void duracionNulaEnModoAdminNoGeneraSlotsYRechazaLaReserva() {
            TurnoService s = conAgendaReal(Fixtures.negocio(true), null, 40);

            assertThatThrownBy(() -> s.iniciarReserva(reserva(sofia.getId(), "09:00")))
                    .isInstanceOf(SlotNoDisponibleException.class);
            verify(turnoRepository, never()).saveAndFlush(any());
        }
    }

    // ------------------------------------------------------------------
    // Liberación de bloqueos vencidos
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("liberarBloqueosVencidos")
    class Liberacion {

        @Test
        void cancelaLosVencidosConSistemaExpiracionYConsultaConElInstanteActual() {
            Turno t1 = turnoDe(sofia, MANIANA, EstadoTurno.PENDIENTE_PAGO);
            t1.setBloqueoExpiraEn(AHORA.minusSeconds(1));
            Turno t2 = turnoDe(camila, MANIANA, EstadoTurno.PENDIENTE_PAGO);
            t2.setBloqueoExpiraEn(AHORA.minusMinutes(30));
            when(turnoRepository.bloquearPendientesVencidos(any())).thenReturn(List.of(t1, t2));

            int liberados = service.liberarBloqueosVencidos();

            ArgumentCaptor<OffsetDateTime> ahora = ArgumentCaptor.forClass(OffsetDateTime.class);
            verify(turnoRepository).bloquearPendientesVencidos(ahora.capture());
            assertThat(ahora.getValue().toInstant()).isEqualTo(CLOCK.instant());
            assertThat(liberados).isEqualTo(2);
            for (Turno t : List.of(t1, t2)) {
                assertThat(t.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
                assertThat(t.getCanceladoPor()).isEqualTo(CanceladoPor.SISTEMA_EXPIRACION);
                assertThat(t.getMotivoCancelacion()).isEqualTo(TurnoService.MOTIVO_EXPIRACION);
                assertThat(t.isReembolsado()).isFalse();
            }
            verify(turnoRepository).saveAll(List.of(t1, t2));
            verifyNoInteractions(notificacionService);
        }

        @Test
        void elSchedulerSigueUsandoLaConsultaGlobalSinLaLiberacionPerezosa() {
            Turno t1 = turnoDe(sofia, MANIANA, EstadoTurno.PENDIENTE_PAGO);
            t1.setBloqueoExpiraEn(AHORA.minusMinutes(5));
            when(turnoRepository.bloquearPendientesVencidos(any())).thenReturn(List.of(t1));

            assertThat(service.liberarBloqueosVencidos()).isEqualTo(1);

            verify(turnoRepository).saveAll(List.of(t1));
            verify(turnoRepository, never()).saveAllAndFlush(any());
            verify(turnoRepository, never()).bloquearPendientesVencidosDeEmpleadoEnFecha(any(), any(), any(), any());
            verify(turnoRepository, never()).saveAndFlush(any());
        }

        @Test
        void sinVencidosNoEscribeNada() {
            when(turnoRepository.bloquearPendientesVencidos(any())).thenReturn(List.of());

            assertThat(service.liberarBloqueosVencidos()).isZero();
            verificarSinEscrituras();
        }
    }

    // ------------------------------------------------------------------
    // Cliente: consultas
    // ------------------------------------------------------------------

    @Nested
    class ConsultasCliente {

        @Test
        void listaSoloLosTurnosDelClienteAutenticado() {
            autenticarCliente();
            Turno t = turnoDe(sofia, MANIANA, EstadoTurno.CONFIRMADO);
            when(turnoRepository.findDeCliente(cliente.getId())).thenReturn(List.of(t));

            assertThat(service.listarMisTurnos()).extracting(TurnoResponse::id).containsExactly(t.getId());
        }

        @Test
        void turnoDeOtroClienteResponde404() {
            autenticarCliente();
            UUID ajeno = UUID.randomUUID();
            when(turnoRepository.findConDetalleByIdAndClienteId(ajeno, cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.obtenerMiTurno(ajeno)).isInstanceOf(RecursoNoEncontradoException.class);
        }

        @Test
        void obtieneSuPropioTurno() {
            autenticarCliente();
            Turno t = turnoDe(sofia, MANIANA, EstadoTurno.CONFIRMADO);
            when(turnoRepository.findConDetalleByIdAndClienteId(t.getId(), cliente.getId())).thenReturn(Optional.of(t));

            assertThat(service.obtenerMiTurno(t.getId()).codigoReserva()).isEqualTo(t.getCodigoReserva());
        }
    }

    // ------------------------------------------------------------------
    // Empleado: solo sus turnos
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Empleado (vista aislada)")
    class Empleado {

        @BeforeEach
        void login() {
            autenticar(sofia);
        }

        @Test
        void marcaEnCursoSuTurnoConfirmadoDelDia() {
            Turno t = turnoDe(sofia, HOY, EstadoTurno.CONFIRMADO);
            when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            TurnoResponse r = service.marcarEnCursoPropio(t.getId());

            assertThat(r.estado()).isEqualTo(EstadoTurno.EN_CURSO);
            verify(turnoRepository).save(t);
        }

        @Test
        void turnoDeUnCompanieroResponde404SinEscrituras() {
            Turno t = turnoDe(camila, HOY, EstadoTurno.CONFIRMADO);
            when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.marcarEnCursoPropio(t.getId()))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            assertThatThrownBy(() -> service.finalizarPropio(t.getId()))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            assertThat(t.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            verificarSinEscrituras();
        }

        @Test
        void turnoDeOtroNegocioResponde404SinEscrituras() {
            UUID turnoAjeno = UUID.randomUUID();
            when(turnoRepository.bloquearDeNegocio(turnoAjeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.marcarEnCursoPropio(turnoAjeno))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEscrituras();
        }

        @Test
        void obtenerTurnoDeUnCompanieroResponde404() {
            Turno t = turnoDe(camila, HOY, EstadoTurno.CONFIRMADO);
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.obtenerTurnoPropio(t.getId()))
                    .isInstanceOf(RecursoNoEncontradoException.class);
        }

        @Test
        void obtieneSuPropioTurno() {
            Turno t = turnoDe(sofia, HOY, EstadoTurno.CONFIRMADO);
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThat(service.obtenerTurnoPropio(t.getId()).id()).isEqualTo(t.getId());
        }

        @Test
        void enCursoSoloElDiaDelTurnoManiana() {
            Turno t = turnoDe(sofia, MANIANA, EstadoTurno.CONFIRMADO);
            when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.marcarEnCursoPropio(t.getId()))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(TurnoService.CODIGO_TURNO_FUERA_DE_FECHA);
            assertThat(t.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            verificarSinEscrituras();
        }

        @Test
        void enCursoSoloElDiaDelTurnoAyer() {
            Turno t = turnoDe(sofia, HOY.minusDays(1), EstadoTurno.CONFIRMADO);
            when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.marcarEnCursoPropio(t.getId()))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(TurnoService.CODIGO_TURNO_FUERA_DE_FECHA);
            verificarSinEscrituras();
        }

        @Test
        void enCursoDesdePendientePagoEsTransicionInvalida() {
            Turno t = turnoDe(sofia, HOY, EstadoTurno.PENDIENTE_PAGO);
            when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.marcarEnCursoPropio(t.getId()))
                    .isInstanceOf(TransicionEstadoInvalidaException.class);
            verificarSinEscrituras();
        }

        @Test
        void turnoEsperandoDecisionDelClienteNoPuedePasarAEnCurso() {
            Turno t = turnoDe(sofia, HOY, EstadoTurno.CONFIRMADO);
            t.setCanceladoPor(CanceladoPor.EMPLEADO);
            t.setMotivoCancelacion("Fiebre");
            when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.marcarEnCursoPropio(t.getId()))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(TurnoService.CODIGO_TURNO_CANCELADO_POR_IMPREVISTO);
            verificarSinEscrituras();
        }

        @Test
        void finalizaDesdeEnCurso() {
            Turno t = turnoDe(sofia, HOY, EstadoTurno.EN_CURSO);
            when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThat(service.finalizarPropio(t.getId()).estado()).isEqualTo(EstadoTurno.FINALIZADO);
            verify(turnoRepository).save(t);
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = "EN_CURSO", mode = EnumSource.Mode.EXCLUDE)
        void finalizarSoloDesdeEnCurso(EstadoTurno estado) {
            Turno t = turnoDe(sofia, HOY, estado);
            when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.finalizarPropio(t.getId()))
                    .isInstanceOf(TransicionEstadoInvalidaException.class);
            assertThat(t.getEstado()).isEqualTo(estado);
            verificarSinEscrituras();
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = {"FINALIZADO", "REPROGRAMADO", "CANCELADO", "EN_CURSO"})
        void enCursoDesdeEstadosNoConfirmadosEsInvalido(EstadoTurno estado) {
            Turno t = turnoDe(sofia, HOY, estado);
            when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.marcarEnCursoPropio(t.getId()))
                    .isInstanceOf(TransicionEstadoInvalidaException.class);
            verificarSinEscrituras();
        }

        @Test
        void listaSusTurnosConRangoPorDefectoDe14DiasYFiltroDeEstado() {
            Turno confirmado = turnoDe(sofia, HOY, EstadoTurno.CONFIRMADO);
            Turno finalizado = turnoDe(sofia, HOY, EstadoTurno.FINALIZADO);
            when(turnoRepository.findDeEmpleadoEntreFechas(negocio.getId(), sofia.getId(), HOY, HOY.plusDays(14)))
                    .thenReturn(List.of(confirmado, finalizado));

            List<TurnoResponse> r = service.listarTurnosPropios(null, null, EstadoTurno.CONFIRMADO);

            assertThat(r).extracting(TurnoResponse::id).containsExactly(confirmado.getId());
        }
    }

    // ------------------------------------------------------------------
    // Admin
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Admin")
    class Admin {

        @BeforeEach
        void login() {
            autenticar(admin);
        }

        @Test
        void marcaEnCursoYFinalizaCualquierTurnoDelNegocio() {
            Turno t = turnoDe(camila, HOY, EstadoTurno.CONFIRMADO);
            when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThat(service.marcarEnCursoNegocio(t.getId()).estado()).isEqualTo(EstadoTurno.EN_CURSO);
            assertThat(service.finalizarNegocio(t.getId()).estado()).isEqualTo(EstadoTurno.FINALIZADO);
        }

        @Test
        void turnoDeOtroNegocioResponde404SinEscrituras() {
            UUID ajeno = UUID.randomUUID();
            when(turnoRepository.bloquearDeNegocio(ajeno, negocio.getId())).thenReturn(Optional.empty());
            when(turnoRepository.findConDetalleByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.marcarEnCursoNegocio(ajeno)).isInstanceOf(RecursoNoEncontradoException.class);
            assertThatThrownBy(() -> service.finalizarNegocio(ajeno)).isInstanceOf(RecursoNoEncontradoException.class);
            assertThatThrownBy(() -> service.obtenerTurnoNegocio(ajeno)).isInstanceOf(RecursoNoEncontradoException.class);
            assertThatThrownBy(() -> service.reasignarEmpleado(ajeno, new ReasignacionEmpleadoRequest(camila.getId())))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEscrituras();
        }

        @Test
        void obtieneTurnoDelNegocio() {
            Turno t = turnoDe(camila, HOY, EstadoTurno.CONFIRMADO);
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThat(service.obtenerTurnoNegocio(t.getId()).empleadoId()).isEqualTo(camila.getId());
        }

        @Nested
        class Agenda {

            @Test
            void filtraPorEmpleadoYEstadoConRangoPorDefectoDe7Dias() {
                Turno a = turnoDe(sofia, HOY, EstadoTurno.CONFIRMADO);
                Turno b = turnoDe(camila, HOY, EstadoTurno.CONFIRMADO);
                Turno c = turnoDe(sofia, HOY, EstadoTurno.CANCELADO);
                when(usuarioNegocioRepository.findByIdAndNegocioId(sofia.getId(), negocio.getId()))
                        .thenReturn(Optional.of(sofia));
                when(turnoRepository.findDeNegocioEntreFechas(negocio.getId(), HOY, HOY.plusDays(7)))
                        .thenReturn(List.of(a, b, c));

                List<TurnoResponse> r = service.listarAgendaNegocio(null, null, null, sofia.getId(),
                        EstadoTurno.CONFIRMADO);

                assertThat(r).extracting(TurnoResponse::id).containsExactly(a.getId());
            }

            @Test
            void fechaPuntualTienePrioridadSobreElRango() {
                when(turnoRepository.findDeNegocioEntreFechas(negocio.getId(), MANIANA, MANIANA)).thenReturn(List.of());

                assertThat(service.listarAgendaNegocio(MANIANA, HOY, HOY.plusDays(3), null, null)).isEmpty();
            }

            @Test
            void empleadoDeOtroNegocioResponde404() {
                UUID ajeno = UUID.randomUUID();
                when(usuarioNegocioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

                assertThatThrownBy(() -> service.listarAgendaNegocio(null, null, null, ajeno, null))
                        .isInstanceOf(RecursoNoEncontradoException.class);
                verify(turnoRepository, never()).findDeNegocioEntreFechas(any(), any(), any());
            }

            @Test
            void rangoInvertidoEsSolicitudInvalida() {
                assertThatThrownBy(() -> service.listarAgendaNegocio(null, HOY, HOY.minusDays(1), null, null))
                        .isInstanceOf(SolicitudInvalidaException.class);
            }

            @Test
            void rangoDe93DiasSePermiteY94No() {
                when(turnoRepository.findDeNegocioEntreFechas(any(), any(), any())).thenReturn(List.of());

                assertThat(service.listarAgendaNegocio(null, HOY, HOY.plusDays(92), null, null)).isEmpty();
                assertThatThrownBy(() -> service.listarAgendaNegocio(null, HOY, HOY.plusDays(93), null, null))
                        .isInstanceOf(SolicitudInvalidaException.class)
                        .extracting(e -> ((MiloException) e).getCodigo())
                        .isEqualTo(TurnoService.CODIGO_RANGO_FECHAS_INVALIDO);
            }
        }

        @Nested
        @DisplayName("crearTurnoManual")
        class TurnoManual {

            private TurnoManualRequest request(UUID empleadoId) {
                return new TurnoManualRequest(cliente.getId(), servicio.getId(), empleadoId, MANIANA,
                        LocalTime.of(10, 0), MetodoPago.TRANSFERENCIA);
            }

            @Test
            void naceConfirmadoConMetodoPagoSinBloqueoYEnviaEmail1() {
                when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
                when(clienteNegocioRepository.findEnCartera(negocio.getId(), cliente.getId()))
                        .thenReturn(Optional.of(Fixtures.vinculo(cliente, negocio, null)));
                when(servicioRepository.findByIdAndNegocioId(servicio.getId(), negocio.getId()))
                        .thenReturn(Optional.of(servicio));
                stubEmpleadoHabilitado(sofia);
                when(agendaService.buscarSlotDisponible(any(), any(), any(), any(), any()))
                        .thenReturn(Optional.of(slot(sofia, "10:00", "11:00")));

                TurnoResponse r = service.crearTurnoManual(request(sofia.getId()));

                ArgumentCaptor<Turno> captor = ArgumentCaptor.forClass(Turno.class);
                verify(turnoRepository).saveAndFlush(captor.capture());
                Turno t = captor.getValue();
                assertThat(t.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
                assertThat(t.getMetodoPago()).isEqualTo(MetodoPago.TRANSFERENCIA);
                assertThat(t.getBloqueoExpiraEn()).isNull();
                assertThat(t.getMontoArs()).isEqualByComparingTo("28500.00");
                assertThat(t.getCliente()).isSameAs(cliente);
                verify(notificacionService).enviarConfirmacion(t);
                assertThat(r.estado()).isEqualTo(EstadoTurno.CONFIRMADO);
            }

            @Test
            void clienteFueraDeLaCarteraResponde404SinEscrituras() {
                when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
                when(clienteNegocioRepository.findEnCartera(negocio.getId(), cliente.getId())).thenReturn(Optional.empty());

                assertThatThrownBy(() -> service.crearTurnoManual(request(sofia.getId())))
                        .isInstanceOf(RecursoNoEncontradoException.class);
                verifyNoInteractions(agendaService);
                verificarSinEscrituras();
            }

            @Test
            void clienteAnonimizadoSeRechaza() {
                Cliente anonimo = Fixtures.cliente("Usuario Anonimizado", true);
                when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
                when(clienteNegocioRepository.findEnCartera(negocio.getId(), cliente.getId()))
                        .thenReturn(Optional.of(Fixtures.vinculo(anonimo, negocio, null)));

                assertThatThrownBy(() -> service.crearTurnoManual(request(sofia.getId())))
                        .isInstanceOf(ReglaNegocioException.class)
                        .extracting(e -> ((MiloException) e).getCodigo())
                        .isEqualTo(CarteraClienteService.CODIGO_CLIENTE_ANONIMIZADO);
                verificarSinEscrituras();
            }

            @Test
            void negocioDeshabilitadoRechazaElAltaManual() {
                negocio.setEstado(EstadoNegocio.DESHABILITADO);
                when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));

                assertThatThrownBy(() -> service.crearTurnoManual(request(sofia.getId())))
                        .isInstanceOf(ReglaNegocioException.class)
                        .extracting(e -> ((MiloException) e).getCodigo())
                        .isEqualTo(TurnoService.CODIGO_NEGOCIO_NO_DISPONIBLE);
                verificarSinEscrituras();
            }

            @Test
            void choqueEnBdNoEnviaEmail() {
                when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
                when(clienteNegocioRepository.findEnCartera(negocio.getId(), cliente.getId()))
                        .thenReturn(Optional.of(Fixtures.vinculo(cliente, negocio, null)));
                when(servicioRepository.findByIdAndNegocioId(servicio.getId(), negocio.getId()))
                        .thenReturn(Optional.of(servicio));
                stubEmpleadoHabilitado(sofia);
                when(agendaService.buscarSlotDisponible(any(), any(), any(), any(), any()))
                        .thenReturn(Optional.of(slot(sofia, "10:00", "11:00")));
                when(turnoRepository.saveAndFlush(any())).thenThrow(ReglasTurnoTest.violacion("23P01", "x"));

                assertThatThrownBy(() -> service.crearTurnoManual(request(sofia.getId())))
                        .isInstanceOf(SlotNoDisponibleException.class);
                verifyNoInteractions(notificacionService);
            }

            @Test
            void liberaElCheckoutVencidoDelSlotAntesDeInsertarYSoloNotificaElTurnoNuevo() {
                when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
                when(clienteNegocioRepository.findEnCartera(negocio.getId(), cliente.getId()))
                        .thenReturn(Optional.of(Fixtures.vinculo(cliente, negocio, null)));
                when(servicioRepository.findByIdAndNegocioId(servicio.getId(), negocio.getId()))
                        .thenReturn(Optional.of(servicio));
                stubEmpleadoHabilitado(sofia);
                when(agendaService.buscarSlotDisponible(any(), any(), any(), any(), any()))
                        .thenReturn(Optional.of(slot(sofia, "10:00", "11:00")));
                Turno vencido = pendienteVencido(sofia, "10:00", "11:00");
                when(turnoRepository.bloquearPendientesVencidosDeEmpleadoEnFecha(negocio.getId(), sofia.getId(), MANIANA, AHORA))
                        .thenReturn(List.of(vencido));

                TurnoResponse r = service.crearTurnoManual(request(sofia.getId()));

                assertExpiradoPorSistema(vencido);
                InOrder orden = inOrder(turnoRepository);
                orden.verify(turnoRepository).saveAllAndFlush(List.of(vencido));
                orden.verify(turnoRepository).saveAndFlush(any(Turno.class));
                assertThat(r.estado()).isEqualTo(EstadoTurno.CONFIRMADO);
                ArgumentCaptor<Turno> notificado = ArgumentCaptor.forClass(Turno.class);
                verify(notificacionService).enviarConfirmacion(notificado.capture());
                assertThat(notificado.getValue()).isNotSameAs(vencido);
                assertThat(notificado.getValue().getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            }

            @Test
            void sinSlotLibreNoLiberaNada() {
                when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
                when(clienteNegocioRepository.findEnCartera(negocio.getId(), cliente.getId()))
                        .thenReturn(Optional.of(Fixtures.vinculo(cliente, negocio, null)));
                when(servicioRepository.findByIdAndNegocioId(servicio.getId(), negocio.getId()))
                        .thenReturn(Optional.of(servicio));
                stubEmpleadoHabilitado(sofia);
                when(agendaService.buscarSlotDisponible(any(), any(), any(), any(), any())).thenReturn(Optional.empty());

                assertThatThrownBy(() -> service.crearTurnoManual(request(sofia.getId())))
                        .isInstanceOf(SlotNoDisponibleException.class);
                verify(turnoRepository, never()).bloquearPendientesVencidosDeEmpleadoEnFecha(any(), any(), any(),
                        any());
                verificarSinEscrituras();
            }

            @Test
            void clienteFueraDeLaCarteraNoLiberaNada() {
                when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
                when(clienteNegocioRepository.findEnCartera(negocio.getId(), cliente.getId())).thenReturn(Optional.empty());

                assertThatThrownBy(() -> service.crearTurnoManual(request(sofia.getId())))
                        .isInstanceOf(RecursoNoEncontradoException.class);
                verify(turnoRepository, never()).bloquearPendientesVencidosDeEmpleadoEnFecha(any(), any(), any(),
                        any());
            }
        }

        @Nested
        @DisplayName("reasignarEmpleado")
        class Reasignacion {

            @Test
            void reasignaAOtroPrestadorYRecalculaHoraFin() {
                Turno t = turnoDe(sofia, MANIANA, EstadoTurno.CONFIRMADO);
                when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));
                stubEmpleadoHabilitado(camila);
                when(agendaService.buscarSlotDisponible(negocio.getId(), servicio.getId(), camila.getId(), MANIANA,
                        LocalTime.of(10, 0))).thenReturn(Optional.of(slot(camila, "10:00", "10:45")));

                TurnoResponse r = service.reasignarEmpleado(t.getId(), new ReasignacionEmpleadoRequest(camila.getId()));

                assertThat(t.getEmpleado()).isSameAs(camila);
                assertThat(t.getHoraFin()).isEqualTo(LocalTime.of(10, 45));
                assertThat(t.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
                assertThat(r.empleadoId()).isEqualTo(camila.getId());
                verify(turnoRepository).saveAndFlush(t);
            }

            @Test
            void mismoEmpleadoEsSolicitudInvalida() {
                Turno t = turnoDe(sofia, MANIANA, EstadoTurno.CONFIRMADO);
                when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

                assertThatThrownBy(() -> service.reasignarEmpleado(t.getId(),
                        new ReasignacionEmpleadoRequest(sofia.getId())))
                        .isInstanceOf(SolicitudInvalidaException.class)
                        .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(TurnoService.CODIGO_MISMO_EMPLEADO);
                verificarSinEscrituras();
            }

            @ParameterizedTest
            @EnumSource(value = EstadoTurno.class, names = {"EN_CURSO", "FINALIZADO", "REPROGRAMADO", "CANCELADO"})
            void estadosNoReasignables(EstadoTurno estado) {
                Turno t = turnoDe(sofia, MANIANA, estado);
                when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

                assertThatThrownBy(() -> service.reasignarEmpleado(t.getId(),
                        new ReasignacionEmpleadoRequest(camila.getId())))
                        .isInstanceOf(ReglaNegocioException.class)
                        .extracting(e -> ((MiloException) e).getCodigo())
                        .isEqualTo(TurnoService.CODIGO_TURNO_NO_REASIGNABLE);
                verificarSinEscrituras();
            }

            @Test
            void turnoEsperandoDecisionNoSeReasigna() {
                Turno t = turnoDe(sofia, MANIANA, EstadoTurno.CONFIRMADO);
                t.setCanceladoPor(CanceladoPor.EMPLEADO);
                t.setMotivoCancelacion("Imprevisto");
                when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

                assertThatThrownBy(() -> service.reasignarEmpleado(t.getId(),
                        new ReasignacionEmpleadoRequest(camila.getId())))
                        .isInstanceOf(ReglaNegocioException.class)
                        .extracting(e -> ((MiloException) e).getCodigo())
                        .isEqualTo(TurnoService.CODIGO_TURNO_CANCELADO_POR_IMPREVISTO);
                verificarSinEscrituras();
            }

            @Test
            void turnoQueYaComenzoNoSeReasigna() {
                Turno t = turnoDe(sofia, HOY, EstadoTurno.CONFIRMADO);
                t.setHoraInicio(LocalTime.of(10, 0));
                when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

                assertThatThrownBy(() -> service.reasignarEmpleado(t.getId(),
                        new ReasignacionEmpleadoRequest(camila.getId())))
                        .isInstanceOf(ReglaNegocioException.class)
                        .extracting(e -> ((MiloException) e).getCodigo())
                        .isEqualTo(TurnoService.CODIGO_TURNO_NO_REASIGNABLE);
                verificarSinEscrituras();
            }

            @Test
            void nuevoPrestadorSinHorarioLibreLanzaSlotNoDisponible() {
                Turno t = turnoDe(sofia, MANIANA, EstadoTurno.CONFIRMADO);
                when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));
                stubEmpleadoHabilitado(camila);
                when(agendaService.buscarSlotDisponible(any(), any(), any(), any(), any())).thenReturn(Optional.empty());

                assertThatThrownBy(() -> service.reasignarEmpleado(t.getId(),
                        new ReasignacionEmpleadoRequest(camila.getId())))
                        .isInstanceOf(SlotNoDisponibleException.class);
                assertThat(t.getEmpleado()).isSameAs(sofia);
                verify(turnoRepository, never()).bloquearPendientesVencidosDeEmpleadoEnFecha(any(), any(), any(),
                        any());
                verificarSinEscrituras();
            }

            @Test
            void liberaElCheckoutVencidoDelNuevoPrestadorAntesDeModificarYGuardarElTurno() {
                Turno t = turnoDe(sofia, MANIANA, EstadoTurno.CONFIRMADO);
                when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));
                stubEmpleadoHabilitado(camila);
                when(agendaService.buscarSlotDisponible(negocio.getId(), servicio.getId(), camila.getId(), MANIANA,
                        LocalTime.of(10, 0))).thenReturn(Optional.of(slot(camila, "10:00", "10:45")));
                Turno vencido = pendienteVencido(camila, "10:00", "11:00");
                when(turnoRepository.bloquearPendientesVencidosDeEmpleadoEnFecha(negocio.getId(), camila.getId(), MANIANA, AHORA))
                        .thenReturn(List.of(vencido));
                // El flush de la liberación no debe arrastrar el cambio de prestador del turno.
                List<UUID> prestadorAlLiberar = new java.util.ArrayList<>();
                when(turnoRepository.saveAllAndFlush(any())).thenAnswer(inv -> {
                    prestadorAlLiberar.add(t.getEmpleado().getId());
                    return inv.getArgument(0);
                });

                TurnoResponse r = service.reasignarEmpleado(t.getId(), new ReasignacionEmpleadoRequest(camila.getId()));

                assertExpiradoPorSistema(vencido);
                assertThat(prestadorAlLiberar).containsExactly(sofia.getId());
                InOrder orden = inOrder(turnoRepository);
                orden.verify(turnoRepository).saveAllAndFlush(List.of(vencido));
                orden.verify(turnoRepository).saveAndFlush(t);
                assertThat(r.empleadoId()).isEqualTo(camila.getId());
                assertThat(t.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
                // Nunca se buscan vencidos del prestador anterior.
                verify(turnoRepository, never()).bloquearPendientesVencidosDeEmpleadoEnFecha(any(),
                        eq(sofia.getId()), any(), any());
            }

            @Test
            void validacionFallidaNoLiberaNada() {
                Turno t = turnoDe(sofia, MANIANA, EstadoTurno.CONFIRMADO);
                when(turnoRepository.bloquearDeNegocio(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

                assertThatThrownBy(() -> service.reasignarEmpleado(t.getId(),
                        new ReasignacionEmpleadoRequest(sofia.getId())))
                        .isInstanceOf(SolicitudInvalidaException.class);
                verify(turnoRepository, never()).bloquearPendientesVencidosDeEmpleadoEnFecha(any(), any(), any(),
                        any());
            }
        }
    }

    // ------------------------------------------------------------------
    // Checkouts no pagados: el negocio no ve la identidad del cliente
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Enmascarado del cliente en PENDIENTE_PAGO")
    class EnmascaradoClientePendiente {

        private Turno pendiente;
        private Turno confirmado;

        @BeforeEach
        void turnos() {
            pendiente = turnoDe(sofia, MANIANA, EstadoTurno.PENDIENTE_PAGO);
            pendiente.setBloqueoExpiraEn(AHORA.plusMinutes(10));
            confirmado = turnoDe(camila, MANIANA, EstadoTurno.CONFIRMADO);
            confirmado.setMetodoPago(MetodoPago.MERCADO_PAGO);
        }

        private void assertEnmascarado(TurnoResponse r) {
            assertThat(r.clienteNombre()).isEqualTo("J***");
            assertThat(r.clienteId()).isNull();
            assertThat(r.toString()).doesNotContain("Juan").doesNotContain("Perez")
                    .doesNotContain(cliente.getId().toString());
        }

        @Test
        void agendaDelAdminEnmascaraSoloLosPendientes() {
            autenticar(admin);
            when(turnoRepository.findDeNegocioEntreFechas(negocio.getId(), HOY, HOY.plusDays(7)))
                    .thenReturn(List.of(pendiente, confirmado));

            List<TurnoResponse> r = service.listarAgendaNegocio(null, null, null, null, null);

            assertEnmascarado(r.get(0));
            assertThat(r.get(1).clienteNombre()).isEqualTo("Juan Perez");
            assertThat(r.get(1).clienteId()).isEqualTo(cliente.getId());
        }

        @Test
        void detalleDelTurnoParaElAdminEnmascaraElPendiente() {
            autenticar(admin);
            when(turnoRepository.findConDetalleByIdAndNegocioId(pendiente.getId(), negocio.getId()))
                    .thenReturn(Optional.of(pendiente));

            assertEnmascarado(service.obtenerTurnoNegocio(pendiente.getId()));
        }

        @Test
        void turnosPropiosDelEmpleadoEnmascaranElPendiente() {
            autenticar(sofia);
            when(turnoRepository.findDeEmpleadoEntreFechas(negocio.getId(), sofia.getId(), HOY, HOY.plusDays(14)))
                    .thenReturn(List.of(pendiente));

            assertEnmascarado(service.listarTurnosPropios(null, null, null).get(0));
        }

        @Test
        void detalleDeTurnoPropioDelEmpleadoEnmascaraElPendiente() {
            autenticar(sofia);
            when(turnoRepository.findConDetalleByIdAndNegocioId(pendiente.getId(), negocio.getId()))
                    .thenReturn(Optional.of(pendiente));

            assertEnmascarado(service.obtenerTurnoPropio(pendiente.getId()));
        }

        @Test
        void reasignarUnPendienteDevuelveElClienteEnmascarado() {
            autenticar(admin);
            when(turnoRepository.bloquearDeNegocio(pendiente.getId(), negocio.getId())).thenReturn(Optional.of(pendiente));
            stubEmpleadoHabilitado(camila);
            when(agendaService.buscarSlotDisponible(negocio.getId(), servicio.getId(), camila.getId(), MANIANA,
                    LocalTime.of(10, 0))).thenReturn(Optional.of(slot(camila, "10:00", "11:00")));

            assertEnmascarado(service.reasignarEmpleado(pendiente.getId(),
                    new ReasignacionEmpleadoRequest(camila.getId())));
        }

        @Test
        void elClienteTitularVeSusDatosCompletosEnSuPendiente() {
            autenticarCliente();
            when(turnoRepository.findConDetalleByIdAndClienteId(pendiente.getId(), cliente.getId()))
                    .thenReturn(Optional.of(pendiente));
            when(turnoRepository.findDeCliente(cliente.getId())).thenReturn(List.of(pendiente));

            TurnoResponse detalle = service.obtenerMiTurno(pendiente.getId());
            TurnoResponse enLista = service.listarMisTurnos().get(0);

            for (TurnoResponse r : List.of(detalle, enLista)) {
                assertThat(r.clienteNombre()).isEqualTo("Juan Perez");
                assertThat(r.clienteId()).isEqualTo(cliente.getId());
            }
        }

        @Test
        void laReservaRecienIniciadaDevuelveAlClienteSusDatosCompletos() {
            stubReservaBase();
            stubEmpleadoHabilitado(sofia);
            when(agendaService.buscarSlotDisponible(negocio.getId(), servicio.getId(), sofia.getId(), MANIANA,
                    LocalTime.of(10, 0))).thenReturn(Optional.of(slot(sofia, "10:00", "11:00")));

            TurnoResponse r = service.iniciarReserva(reserva(sofia.getId(), "10:00"));

            assertThat(r.estado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            assertThat(r.clienteNombre()).isEqualTo("Juan Perez");
            assertThat(r.clienteId()).isEqualTo(cliente.getId());
        }

        @Test
        void vistaSeDerivaDelRolYEsFailClosedSinPrincipal() {
            when(authContext.usuarioActualOpcional()).thenReturn(Optional.empty());
            assertThat(service.vistaActual()).isEqualTo(TurnoMapper.Vista.NEGOCIO);

            autenticar(admin);
            assertThat(service.vistaActual()).isEqualTo(TurnoMapper.Vista.NEGOCIO);

            autenticar(sofia);
            assertThat(service.vistaActual()).isEqualTo(TurnoMapper.Vista.NEGOCIO);

            autenticarCliente();
            assertThat(service.vistaActual()).isEqualTo(TurnoMapper.Vista.TITULAR);
        }

        @Test
        void unOwnerNoRecibeLaVistaDelTitular() {
            when(authContext.usuarioActualOpcional()).thenReturn(Optional.of(
                    new UsuarioAutenticado(UUID.randomUUID(), "owner@milo.test", RolSistema.OWNER, null)));

            assertThat(service.vistaActual()).isEqualTo(TurnoMapper.Vista.NEGOCIO);
        }
    }
}
