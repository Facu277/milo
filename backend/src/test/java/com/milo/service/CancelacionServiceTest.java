package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
import com.milo.dto.agenda.SlotDisponibleResponse;
import com.milo.dto.turno.CancelacionClienteRequest;
import com.milo.dto.turno.MotivoCancelacionRequest;
import com.milo.dto.turno.ReprogramacionRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.MiloException;
import com.milo.exception.PoliticaReprogramacionException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SlotNoDisponibleException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.exception.TransicionEstadoInvalidaException;
import com.milo.repository.TurnoRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CancelacionServiceTest {

    /** Turno original: sábado 12/12/2026 10:00 (Argentina). */
    private static final LocalDate FECHA_TURNO = LocalDate.of(2026, 12, 12);
    private static final LocalDate NUEVA_FECHA = LocalDate.of(2026, 12, 15);
    /** Exactamente 48:00:00 antes del turno. */
    private static final Clock CLOCK_48H = Fixtures.clockEn(LocalDate.of(2026, 12, 10), LocalTime.of(10, 0));
    /** 47:59:59 antes del turno. */
    private static final Clock CLOCK_47_59_59 = Fixtures.clockEn(LocalDate.of(2026, 12, 10), LocalTime.of(10, 0, 1));

    @Mock private TurnoRepository turnoRepository;
    @Mock private TurnoService turnoService;
    @Mock private NotificacionSimuladaService notificacionService;
    @Mock private AuthContext authContext;

    private final ReservaProperties props = new ReservaProperties(10, 48, 3);
    private CancelacionService service;

    private Negocio negocio;
    private Servicio servicio;
    private UsuarioNegocio sofia;
    private UsuarioNegocio camila;
    private UsuarioNegocio admin;
    private Cliente cliente;
    private Turno turno;

    @BeforeEach
    void setUp() {
        negocio = Fixtures.negocio(true);
        servicio = Fixtures.servicio(negocio, "Limpieza Facial Profunda", 60);
        servicio.setMontoArs(new BigDecimal("28500.00"));
        sofia = Fixtures.usuario(negocio, "Sofia Mendez", RolSistema.EMPLEADO);
        camila = Fixtures.usuario(negocio, "Camila Rojas", RolSistema.EMPLEADO);
        admin = Fixtures.usuario(negocio, "Lucia Fernandez", RolSistema.ADMIN);
        cliente = Fixtures.cliente("Juan Perez", false);
        turno = Fixtures.turno(negocio, sofia, servicio, FECHA_TURNO, "10:00", "11:00", EstadoTurno.CONFIRMADO);
        turno.setCliente(cliente);
        turno.setMetodoPago(MetodoPago.MERCADO_PAGO);
        usarReloj(CLOCK_48H);
    }

    private void usarReloj(Clock clock) {
        service = new CancelacionService(turnoRepository, turnoService, notificacionService, props, authContext, clock);
        lenient().when(turnoService.aResponse(any(Turno.class)))
                .thenAnswer(inv -> TurnoMapper.aResponse(inv.getArgument(0), clock.instant(), props.politicaReprogramacion(),
                        TurnoMapper.Vista.TITULAR));
    }

    private void loginCliente() {
        lenient().when(authContext.usuarioActual())
                .thenReturn(new UsuarioAutenticado(cliente.getId(), cliente.getEmail(), RolSistema.CLIENTE, null));
        lenient().when(turnoRepository.bloquearDeCliente(turno.getId(), cliente.getId())).thenReturn(Optional.of(turno));
    }

    private void login(UsuarioNegocio u) {
        lenient().when(authContext.usuarioActual()).thenReturn(Fixtures.autenticado(u));
        lenient().when(authContext.negocioIdActual()).thenReturn(negocio.getId());
        lenient().when(turnoRepository.bloquearDeNegocio(turno.getId(), negocio.getId())).thenReturn(Optional.of(turno));
    }

    private void marcarEsperandoDecision(CanceladoPor por) {
        turno.setCanceladoPor(por);
        turno.setMotivoCancelacion("Corte de luz en el local");
    }

    /** Stubs del alta del turno nuevo en la reprogramación. */
    private void stubNuevoSlot(UsuarioNegocio empleado, UUID empleadoPedido) {
        SlotDisponibleResponse slot = new SlotDisponibleResponse(empleado.getId(), empleado.getNombreCompleto(),
                LocalTime.of(15, 0), LocalTime.of(16, 0), 60);
        when(turnoService.resolverSlot(negocio, servicio, empleadoPedido, NUEVA_FECHA, LocalTime.of(15, 0)))
                .thenReturn(slot);
        when(turnoService.empleadoDelSlot(negocio, slot)).thenReturn(empleado);
        when(turnoService.nuevoTurno(eq(negocio), eq(cliente), eq(empleado), eq(servicio), eq(NUEVA_FECHA), eq(slot),
                eq(EstadoTurno.CONFIRMADO))).thenAnswer(inv -> {
                    Turno n = new Turno();
                    n.setId(UUID.randomUUID());
                    n.setCodigoReserva("TRN-NUEVO2");
                    n.setNegocio(negocio);
                    n.setCliente(cliente);
                    n.setEmpleado(empleado);
                    n.setServicio(servicio);
                    n.setFecha(NUEVA_FECHA);
                    n.setHoraInicio(slot.horaInicio());
                    n.setHoraFin(slot.horaFin());
                    n.setLugar(negocio.getDireccionLocal());
                    n.setEstado(EstadoTurno.CONFIRMADO);
                    return n;
                });
        when(turnoService.guardar(any(Turno.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private ReprogramacionRequest nuevoHorario(UUID empleadoId) {
        return new ReprogramacionRequest(NUEVA_FECHA, LocalTime.of(15, 0), empleadoId);
    }

    private void verificarSinEscrituras() {
        verify(turnoRepository, never()).save(any());
        verify(turnoRepository, never()).saveAndFlush(any());
        verify(turnoService, never()).guardar(any());
        verify(turnoService, never()).liberarBloqueosVencidosQueSolapan(any(), any(), any());
        verifyNoInteractions(notificacionService);
    }

    // ------------------------------------------------------------------
    // Reprogramación por el cliente
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("reprogramarPorCliente")
    class Reprogramacion {

        @BeforeEach
        void login() {
            loginCliente();
        }

        @Test
        void conExactamente48HsSePermiteYTrasladaElPagoSinCosto() {
            turno.setComprobanteUrl(null);
            stubNuevoSlot(sofia, null);

            TurnoResponse r = service.reprogramarPorCliente(turno.getId(), nuevoHorario(null));

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.REPROGRAMADO);
            verify(turnoRepository).saveAndFlush(turno);
            ArgumentCaptor<Turno> nuevo = ArgumentCaptor.forClass(Turno.class);
            verify(turnoService).guardar(nuevo.capture());
            Turno n = nuevo.getValue();
            assertThat(n.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            assertThat(n.getMontoArs()).isEqualByComparingTo("28500.00");
            assertThat(n.getMetodoPago()).isEqualTo(MetodoPago.MERCADO_PAGO);
            assertThat(n.getFecha()).isEqualTo(NUEVA_FECHA);
            assertThat(n.getCanceladoPor()).isNull();
            assertThat(n.isReembolsado()).isFalse();
            verify(notificacionService).enviarConfirmacion(n);
            assertThat(r.estado()).isEqualTo(EstadoTurno.CONFIRMADO);
            assertThat(r.codigoReserva()).isEqualTo("TRN-NUEVO2");
        }

        @Test
        void conservaElComprobanteDeTransferencia() {
            turno.setMetodoPago(MetodoPago.TRANSFERENCIA);
            turno.setComprobanteUrl("simulado://comprobantes/TRN-1/c.pdf");
            stubNuevoSlot(sofia, null);

            service.reprogramarPorCliente(turno.getId(), nuevoHorario(null));

            ArgumentCaptor<Turno> nuevo = ArgumentCaptor.forClass(Turno.class);
            verify(turnoService).guardar(nuevo.capture());
            assertThat(nuevo.getValue().getMetodoPago()).isEqualTo(MetodoPago.TRANSFERENCIA);
            assertThat(nuevo.getValue().getComprobanteUrl()).isEqualTo("simulado://comprobantes/TRN-1/c.pdf");
        }

        @Test
        void conOtroPrestadorPedidoExplicitamente() {
            stubNuevoSlot(camila, camila.getId());

            TurnoResponse r = service.reprogramarPorCliente(turno.getId(), nuevoHorario(camila.getId()));

            assertThat(r.empleadoId()).isEqualTo(camila.getId());
        }

        @Test
        void con47h59m59sLanzaExcepcionDePoliticaSinEscrituras() {
            usarReloj(CLOCK_47_59_59);

            assertThatThrownBy(() -> service.reprogramarPorCliente(turno.getId(), nuevoHorario(null)))
                    .isInstanceOf(PoliticaReprogramacionException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(PoliticaReprogramacionException.CODIGO);
            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            verify(turnoService, never()).resolverSlot(any(), any(), any(), any(), any());
            verificarSinEscrituras();
        }

        @Test
        void turnoEsperandoDecisionPorEmergenciaSeReprogramaSinReglaDe48Hs() {
            usarReloj(Fixtures.clockEn(FECHA_TURNO, LocalTime.of(8, 0)));
            marcarEsperandoDecision(CanceladoPor.EMPLEADO);
            stubNuevoSlot(sofia, null);

            TurnoResponse r = service.reprogramarPorCliente(turno.getId(), nuevoHorario(null));

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.REPROGRAMADO);
            assertThat(turno.isReembolsado()).isFalse();
            ArgumentCaptor<Turno> nuevo = ArgumentCaptor.forClass(Turno.class);
            verify(turnoService).guardar(nuevo.capture());
            assertThat(nuevo.getValue().getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            assertThat(nuevo.getValue().getMontoArs()).isEqualByComparingTo("28500.00");
            assertThat(nuevo.getValue().getMetodoPago()).isEqualTo(MetodoPago.MERCADO_PAGO);
            assertThat(nuevo.getValue().getCanceladoPor()).isNull();
            assertThat(r.esperandoDecisionCliente()).isFalse();
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = "CONFIRMADO", mode = EnumSource.Mode.EXCLUDE)
        void soloSeReprogramanTurnosConfirmados(EstadoTurno estado) {
            turno.setEstado(estado);

            assertThatThrownBy(() -> service.reprogramarPorCliente(turno.getId(), nuevoHorario(null)))
                    .isInstanceOf(TransicionEstadoInvalidaException.class);
            verificarSinEscrituras();
        }

        @Test
        void mismoHorarioYPrestadorEsSolicitudInvalida() {
            ReprogramacionRequest mismo = new ReprogramacionRequest(FECHA_TURNO, LocalTime.of(10, 0), sofia.getId());

            assertThatThrownBy(() -> service.reprogramarPorCliente(turno.getId(), mismo))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(CancelacionService.CODIGO_MISMO_HORARIO);
            verificarSinEscrituras();
        }

        @Test
        void negocioDeshabilitadoImpideReprogramar() {
            negocio.setEstado(EstadoNegocio.DESHABILITADO);

            assertThatThrownBy(() -> service.reprogramarPorCliente(turno.getId(), nuevoHorario(null)))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(TurnoService.CODIGO_NEGOCIO_NO_DISPONIBLE);
            verificarSinEscrituras();
        }

        @Test
        void nuevoHorarioOcupadoPropagaSlotNoDisponibleSinEmail() {
            when(turnoService.resolverSlot(any(), any(), any(), any(), any())).thenThrow(new SlotNoDisponibleException());

            assertThatThrownBy(() -> service.reprogramarPorCliente(turno.getId(), nuevoHorario(null)))
                    .isInstanceOf(SlotNoDisponibleException.class);
            verify(turnoService, never()).guardar(any());
            verify(turnoService, never()).liberarBloqueosVencidosQueSolapan(any(), any(), any());
            verifyNoInteractions(notificacionService);
        }

        @Test
        void liberaLosCheckoutsVencidosDelNuevoHorarioDespuesDeResolverElSlotYAntesDeGuardar() {
            stubNuevoSlot(sofia, null);

            service.reprogramarPorCliente(turno.getId(), nuevoHorario(null));

            ArgumentCaptor<SlotDisponibleResponse> slot = ArgumentCaptor.forClass(SlotDisponibleResponse.class);
            InOrder orden = inOrder(turnoRepository, turnoService);
            orden.verify(turnoRepository).saveAndFlush(turno);
            orden.verify(turnoService).resolverSlot(negocio, servicio, null, NUEVA_FECHA, LocalTime.of(15, 0));
            orden.verify(turnoService).empleadoDelSlot(eq(negocio), any());
            orden.verify(turnoService).liberarBloqueosVencidosQueSolapan(eq(negocio.getId()), slot.capture(),
                    eq(NUEVA_FECHA));
            orden.verify(turnoService).guardar(any(Turno.class));
            assertThat(slot.getValue().empleadoId()).isEqualTo(sofia.getId());
            assertThat(slot.getValue().horaInicio()).isEqualTo(LocalTime.of(15, 0));
            assertThat(slot.getValue().horaFin()).isEqualTo(LocalTime.of(16, 0));
        }

        @Test
        void conOtroPrestadorLiberaSoloEnLaAgendaDelPrestadorElegido() {
            stubNuevoSlot(camila, camila.getId());

            service.reprogramarPorCliente(turno.getId(), nuevoHorario(camila.getId()));

            ArgumentCaptor<SlotDisponibleResponse> slot = ArgumentCaptor.forClass(SlotDisponibleResponse.class);
            verify(turnoService).liberarBloqueosVencidosQueSolapan(eq(negocio.getId()), slot.capture(),
                    eq(NUEVA_FECHA));
            assertThat(slot.getValue().empleadoId()).isEqualTo(camila.getId());
        }

        @Test
        void siLaLiberacionInformaSlotNoDisponibleNoSeGuardaNiNotifica() {
            SlotDisponibleResponse slot = new SlotDisponibleResponse(sofia.getId(), sofia.getNombreCompleto(),
                    LocalTime.of(15, 0), LocalTime.of(16, 0), 60);
            when(turnoService.resolverSlot(negocio, servicio, null, NUEVA_FECHA, LocalTime.of(15, 0))).thenReturn(slot);
            when(turnoService.empleadoDelSlot(negocio, slot)).thenReturn(sofia);
            when(turnoService.liberarBloqueosVencidosQueSolapan(negocio.getId(), slot, NUEVA_FECHA))
                    .thenThrow(new SlotNoDisponibleException());

            assertThatThrownBy(() -> service.reprogramarPorCliente(turno.getId(), nuevoHorario(null)))
                    .isInstanceOf(SlotNoDisponibleException.class);
            verify(turnoService, never()).nuevoTurno(any(), any(), any(), any(), any(), any(), any());
            verify(turnoService, never()).guardar(any());
            verifyNoInteractions(notificacionService);
        }

        @Test
        void turnoDeOtroClienteResponde404SinEscrituras() {
            UUID ajeno = UUID.randomUUID();
            when(turnoRepository.bloquearDeCliente(ajeno, cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.reprogramarPorCliente(ajeno, nuevoHorario(null)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEscrituras();
        }
    }

    // ------------------------------------------------------------------
    // Cancelación definitiva por el cliente
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("cancelarPorCliente")
    class CancelacionCliente {

        @BeforeEach
        void login() {
            loginCliente();
        }

        @Test
        void retieneEl100PorCientoConReembolsadoFalse() {
            usarReloj(CLOCK_47_59_59);

            TurnoResponse r = service.cancelarPorCliente(turno.getId(), new CancelacionClienteRequest(true));

            ArgumentCaptor<Turno> captor = ArgumentCaptor.forClass(Turno.class);
            verify(turnoRepository).save(captor.capture());
            Turno t = captor.getValue();
            assertThat(t.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(t.getCanceladoPor()).isEqualTo(CanceladoPor.CLIENTE);
            assertThat(t.isReembolsado()).isFalse();
            assertThat(t.getMotivoCancelacion()).isEqualTo(CancelacionService.MOTIVO_CLIENTE_CON_PAGO);
            assertThat(r.reembolsado()).isFalse();
            verifyNoInteractions(notificacionService);
        }

        @Test
        void tambienSePuedeCancelarConMasDe48Hs() {
            service.cancelarPorCliente(turno.getId(), new CancelacionClienteRequest(true));

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(turno.isReembolsado()).isFalse();
        }

        @Test
        void checkoutPendienteCanceladoSinPagoUsaMotivoDeAbandono() {
            turno.setEstado(EstadoTurno.PENDIENTE_PAGO);
            turno.setMetodoPago(null);

            service.cancelarPorCliente(turno.getId(), new CancelacionClienteRequest(true));

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(turno.getCanceladoPor()).isEqualTo(CanceladoPor.CLIENTE);
            assertThat(turno.getMotivoCancelacion()).isEqualTo(CancelacionService.MOTIVO_CLIENTE_SIN_PAGO);
            assertThat(turno.isReembolsado()).isFalse();
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(booleans = false)
        void checkoutPendienteSeCancelaSinAceptarLaNoDevolucion(Boolean acepto) {
            turno.setEstado(EstadoTurno.PENDIENTE_PAGO);
            turno.setMetodoPago(null);

            service.cancelarPorCliente(turno.getId(), acepto == null ? null : new CancelacionClienteRequest(acepto));

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(turno.getCanceladoPor()).isEqualTo(CanceladoPor.CLIENTE);
            assertThat(turno.getMotivoCancelacion()).isEqualTo(CancelacionService.MOTIVO_CLIENTE_SIN_PAGO);
            assertThat(turno.isReembolsado()).isFalse();
            verify(turnoRepository).save(turno);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(booleans = false)
        void exigeAceptarLaNoDevolucion(Boolean acepto) {
            assertThatThrownBy(() -> service.cancelarPorCliente(turno.getId(), new CancelacionClienteRequest(acepto)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(CancelacionService.CODIGO_CONFIRMACION_NO_REEMBOLSO);
            verificarSinEscrituras();
        }

        @Test
        void requestNuloTambienSeRechaza() {
            assertThatThrownBy(() -> service.cancelarPorCliente(turno.getId(), null))
                    .isInstanceOf(SolicitudInvalidaException.class);
            verificarSinEscrituras();
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = {"EN_CURSO", "FINALIZADO", "REPROGRAMADO", "CANCELADO"})
        void estadosNoCancelables(EstadoTurno estado) {
            turno.setEstado(estado);

            assertThatThrownBy(() -> service.cancelarPorCliente(turno.getId(), new CancelacionClienteRequest(true)))
                    .isInstanceOf(TransicionEstadoInvalidaException.class);
            verificarSinEscrituras();
        }

        @Test
        void turnoEnEsperaDeDecisionCanceladoPorLaViaComunSeReembolsaSinExigirAceptarNoReembolso() {
            marcarEsperandoDecision(CanceladoPor.EMPLEADO);

            // Termina reembolsando el 100 %: no hay pérdida que aceptar, el cuerpo puede omitirse.
            TurnoResponse r = service.cancelarPorCliente(turno.getId(), null);

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(turno.isReembolsado()).isTrue();
            assertThat(turno.getCanceladoPor()).isEqualTo(CanceladoPor.EMPLEADO);
            assertThat(r.reembolsado()).isTrue();
            verify(turnoRepository).save(turno);
        }

        @Test
        void turnoDeOtroClienteResponde404SinEscrituras() {
            UUID ajeno = UUID.randomUUID();
            when(turnoRepository.bloquearDeCliente(ajeno, cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.cancelarPorCliente(ajeno, new CancelacionClienteRequest(true)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEscrituras();
        }
    }

    // ------------------------------------------------------------------
    // Cancelar con reembolso (botón del Email 3)
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("cancelarConReembolso")
    class CancelarConReembolso {

        @BeforeEach
        void login() {
            loginCliente();
        }

        @Test
        void trasEmergenciaDelEmpleadoCancelaConReembolsoDel100() {
            marcarEsperandoDecision(CanceladoPor.EMPLEADO);

            TurnoResponse r = service.cancelarConReembolso(turno.getId());

            ArgumentCaptor<Turno> captor = ArgumentCaptor.forClass(Turno.class);
            verify(turnoRepository).save(captor.capture());
            assertThat(captor.getValue().getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(captor.getValue().isReembolsado()).isTrue();
            assertThat(captor.getValue().getCanceladoPor()).isEqualTo(CanceladoPor.EMPLEADO);
            assertThat(captor.getValue().getMotivoCancelacion()).isEqualTo("Corte de luz en el local");
            assertThat(r.reembolsado()).isTrue();
        }

        @Test
        void sinEmergenciaPreviaNoCorrespondeReembolso() {
            assertThatThrownBy(() -> service.cancelarConReembolso(turno.getId()))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(CancelacionService.CODIGO_REEMBOLSO_NO_CORRESPONDE);
            assertThat(turno.isReembolsado()).isFalse();
            verificarSinEscrituras();
        }

        @Test
        void turnoYaCanceladoPorElClienteNoSeReembolsa() {
            turno.setEstado(EstadoTurno.CANCELADO);
            turno.setCanceladoPor(CanceladoPor.CLIENTE);

            assertThatThrownBy(() -> service.cancelarConReembolso(turno.getId()))
                    .isInstanceOf(ReglaNegocioException.class);
            verificarSinEscrituras();
        }
    }

    // ------------------------------------------------------------------
    // Emergencia del prestador
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("cancelarPorEmergencia")
    class Emergencia {

        @Test
        void empleadoExigeMotivoDisparaEmail3YDejaElTurnoEsperandoDecision() {
            login(sofia);

            TurnoResponse r = service.cancelarPorEmergencia(turno.getId(),
                    new MotivoCancelacionRequest("  Fiebre alta  "));

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            assertThat(turno.getCanceladoPor()).isEqualTo(CanceladoPor.EMPLEADO);
            assertThat(turno.getMotivoCancelacion()).isEqualTo("Fiebre alta");
            assertThat(turno.isReembolsado()).isFalse();
            verify(turnoRepository).save(turno);
            verify(notificacionService).enviarCancelacionPorImprevisto(turno);
            assertThat(r.esperandoDecisionCliente()).isTrue();
            assertThat(r.reprogramable()).isTrue();
        }

        @Test
        void adminQuePrestaQuedaRegistradoComoAdmin() {
            turno.setEmpleado(admin);
            login(admin);

            service.cancelarPorEmergencia(turno.getId(), new MotivoCancelacionRequest("Urgencia familiar"));

            assertThat(turno.getCanceladoPor()).isEqualTo(CanceladoPor.ADMIN);
            verify(notificacionService).enviarCancelacionPorImprevisto(turno);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "   "})
        void sinMotivoSeRechazaSinEmail(String motivo) {
            login(sofia);

            assertThatThrownBy(() -> service.cancelarPorEmergencia(turno.getId(), new MotivoCancelacionRequest(motivo)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(CancelacionService.CODIGO_MOTIVO_REQUERIDO);
            assertThat(turno.getCanceladoPor()).isNull();
            verificarSinEscrituras();
        }

        @Test
        void requestNuloSeRechaza() {
            login(sofia);

            assertThatThrownBy(() -> service.cancelarPorEmergencia(turno.getId(), null))
                    .isInstanceOf(SolicitudInvalidaException.class);
            verificarSinEscrituras();
        }

        @Test
        void turnoDeUnCompanieroResponde404() {
            turno.setEmpleado(camila);
            login(sofia);

            assertThatThrownBy(() -> service.cancelarPorEmergencia(turno.getId(), new MotivoCancelacionRequest("x")))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEscrituras();
        }

        @Test
        void turnoDeOtroNegocioResponde404() {
            login(sofia);
            UUID ajeno = UUID.randomUUID();
            when(turnoRepository.bloquearDeNegocio(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.cancelarPorEmergencia(ajeno, new MotivoCancelacionRequest("x")))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEscrituras();
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = "CONFIRMADO", mode = EnumSource.Mode.EXCLUDE)
        void soloAplicaATurnosConfirmados(EstadoTurno estado) {
            turno.setEstado(estado);
            login(sofia);

            assertThatThrownBy(() -> service.cancelarPorEmergencia(turno.getId(), new MotivoCancelacionRequest("x")))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(CancelacionService.CODIGO_EMERGENCIA_NO_APLICA);
            verificarSinEscrituras();
        }

        @Test
        void segundaEmergenciaSobreElMismoTurnoEsConflicto() {
            marcarEsperandoDecision(CanceladoPor.EMPLEADO);
            login(sofia);

            assertThatThrownBy(() -> service.cancelarPorEmergencia(turno.getId(), new MotivoCancelacionRequest("otra")))
                    .isInstanceOf(ConflictoException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(CancelacionService.CODIGO_EMERGENCIA_YA_NOTIFICADA);
            assertThat(turno.getMotivoCancelacion()).isEqualTo("Corte de luz en el local");
            verificarSinEscrituras();
        }
    }

    // ------------------------------------------------------------------
    // Cancelación por el ADMIN
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("cancelarPorAdmin")
    class CancelacionAdmin {

        @BeforeEach
        void loginAdmin() {
            login(admin);
        }

        @Test
        void pendientePagoSeCancelaSinEmailNiReembolso() {
            turno.setEstado(EstadoTurno.PENDIENTE_PAGO);
            turno.setMetodoPago(null);

            service.cancelarPorAdmin(turno.getId(), new MotivoCancelacionRequest("Cliente llamó para anular"));

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(turno.getCanceladoPor()).isEqualTo(CanceladoPor.ADMIN);
            assertThat(turno.getMotivoCancelacion()).isEqualTo("Cliente llamó para anular");
            assertThat(turno.isReembolsado()).isFalse();
            verify(turnoRepository).save(turno);
            verifyNoInteractions(notificacionService);
        }

        @Test
        void confirmadoSigueElCircuitoDeEmergenciaConEmail3() {
            TurnoResponse r = service.cancelarPorAdmin(turno.getId(), new MotivoCancelacionRequest("Inundación"));

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            assertThat(turno.getCanceladoPor()).isEqualTo(CanceladoPor.ADMIN);
            assertThat(turno.getMotivoCancelacion()).isEqualTo("Inundación");
            verify(notificacionService).enviarCancelacionPorImprevisto(turno);
            assertThat(r.esperandoDecisionCliente()).isTrue();
        }

        @Test
        void segundaCancelacionSobreTurnoEnEsperaLoCierraConReembolsoDel100() {
            marcarEsperandoDecision(CanceladoPor.EMPLEADO);

            TurnoResponse r = service.cancelarPorAdmin(turno.getId(), new MotivoCancelacionRequest("Sin respuesta"));

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(turno.isReembolsado()).isTrue();
            assertThat(r.reembolsado()).isTrue();
            verify(turnoRepository).save(turno);
            verifyNoInteractions(notificacionService);
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = {"EN_CURSO", "FINALIZADO", "REPROGRAMADO", "CANCELADO"})
        void estadosNoCancelablesPorElAdmin(EstadoTurno estado) {
            turno.setEstado(estado);

            assertThatThrownBy(() -> service.cancelarPorAdmin(turno.getId(), new MotivoCancelacionRequest("x")))
                    .isInstanceOf(TransicionEstadoInvalidaException.class);
            verificarSinEscrituras();
        }

        @Test
        void exigeMotivoAntesDeBuscarElTurno() {
            assertThatThrownBy(() -> service.cancelarPorAdmin(turno.getId(), new MotivoCancelacionRequest(" ")))
                    .isInstanceOf(SolicitudInvalidaException.class);
            verify(turnoRepository, never()).bloquearDeNegocio(any(), any());
            verificarSinEscrituras();
        }

        @Test
        void turnoDeOtroNegocioResponde404SinEscrituras() {
            UUID ajeno = UUID.randomUUID();
            when(turnoRepository.bloquearDeNegocio(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.cancelarPorAdmin(ajeno, new MotivoCancelacionRequest("x")))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEscrituras();
        }
    }
}
