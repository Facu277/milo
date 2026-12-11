package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.ClienteNegocio;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.metricas.MetricasAdminResponse;
import com.milo.dto.metricas.MetricasAdminResponse.OcupacionEmpleado;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.AgendaEmpleadoRepository;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.projection.ConteoPorCliente;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MetricasAdminServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);
    private static final Clock CLOCK = Fixtures.clockEn(HOY, LocalTime.of(10, 0));
    /** Período de 10 días: martes 01/12 a jueves 10/12/2026. */
    private static final LocalDate DESDE = LocalDate.of(2026, 12, 1);
    private static final LocalDate HASTA = HOY;

    @Mock private TurnoRepository turnoRepository;
    @Mock private AgendaEmpleadoRepository agendaRepository;
    @Mock private ClienteNegocioRepository clienteNegocioRepository;
    @Mock private AuthContext authContext;

    private MetricasAdminService service;
    private Negocio negocio;
    private Servicio limpieza;
    private Servicio manicuria;
    private UsuarioNegocio sofia;
    private UsuarioNegocio camila;
    private Cliente juan;
    private Cliente flor;
    private Cliente tomas;

    private final List<Turno> todos = new ArrayList<>();
    private final List<Turno> facturables = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new MetricasAdminService(turnoRepository, agendaRepository, clienteNegocioRepository, authContext, CLOCK);
        negocio = Fixtures.negocio(true);
        limpieza = Fixtures.servicio(negocio, "Limpieza Facial", 60);
        manicuria = Fixtures.servicio(negocio, "Manicuria", 45);
        sofia = Fixtures.usuario(negocio, "Sofia Mendez", RolSistema.EMPLEADO);
        camila = Fixtures.usuario(negocio, "Camila Rojas", RolSistema.EMPLEADO);
        juan = Fixtures.cliente("Juan Perez", false);
        flor = Fixtures.cliente("Flor Diaz", false);
        tomas = Fixtures.cliente("Tomas Gutierrez", false);
        lenient().when(authContext.negocioIdActual()).thenReturn(negocio.getId());
        lenient().when(turnoRepository.findDeNegocioEntreFechas(any(), any(), any())).thenReturn(todos);
        lenient().when(turnoRepository.findFacturablesDeNegocioEntre(any(), any(), any())).thenReturn(facturables);
        lenient().when(agendaRepository.findDeNegocio(any())).thenReturn(List.of());
        lenient().when(clienteNegocioRepository.findCarteraDeNegocio(any())).thenReturn(List.of());
        lenient().when(turnoRepository.contarFinalizadosPorCliente(any())).thenReturn(List.of());
    }

    private Turno turno(UsuarioNegocio empleado, Servicio servicio, Cliente cliente, LocalDate fecha, String inicio,
            String fin, EstadoTurno estado, String monto, MetodoPago metodo) {
        Turno t = Fixtures.turno(negocio, empleado, servicio, fecha, inicio, fin, estado);
        t.setCliente(cliente);
        t.setMontoArs(new BigDecimal(monto));
        t.setMetodoPago(metodo);
        return t;
    }

    private static ConteoPorCliente conteo(UUID clienteId, long total) {
        return new ConteoPorCliente() {
            @Override
            public UUID getClienteId() {
                return clienteId;
            }

            @Override
            public Long getTotal() {
                return total;
            }
        };
    }

    private ClienteNegocio vinculo(Cliente c, String primerTurno) {
        return new ClienteNegocio(c, negocio, OffsetDateTime.parse(primerTurno));
    }

    // ------------------------------------------------------------------
    // Período
    // ------------------------------------------------------------------

    @Nested
    class Periodo {

        @Test
        void porDefectoUltimos30DiasHastaHoyYAisladoPorNegocio() {
            MetricasAdminResponse r = service.obtener(null, null);

            assertThat(r.desde()).isEqualTo(HOY.minusDays(29));
            assertThat(r.hasta()).isEqualTo(HOY);
            assertThat(r.negocioId()).isEqualTo(negocio.getId());
            verify(turnoRepository).findDeNegocioEntreFechas(negocio.getId(), HOY.minusDays(29), HOY);
            verify(turnoRepository).findFacturablesDeNegocioEntre(negocio.getId(), HOY.minusDays(29), HOY);
            verify(turnoRepository).facturacionDeNegocioEntre(negocio.getId(), HOY.minusDays(59), HOY.minusDays(30));
            verify(agendaRepository).findDeNegocio(negocio.getId());
            verify(clienteNegocioRepository).findCarteraDeNegocio(negocio.getId());
            verify(turnoRepository).contarFinalizadosPorCliente(negocio.getId());
        }

        @Test
        void periodoAnteriorTieneLaMismaLongitud() {
            service.obtener(DESDE, HASTA);

            verify(turnoRepository).facturacionDeNegocioEntre(negocio.getId(), LocalDate.of(2026, 11, 21),
                    LocalDate.of(2026, 11, 30));
        }

        @Test
        void rangoInvertidoEsSolicitudInvalida() {
            assertThatThrownBy(() -> service.obtener(HASTA, DESDE)).isInstanceOf(SolicitudInvalidaException.class);
            verify(turnoRepository, never()).findDeNegocioEntreFechas(any(), any(), any());
        }

        @Test
        void rangoDe366DiasSePermiteY367No() {
            service.obtener(HOY.minusDays(365), HOY);
            assertThatThrownBy(() -> service.obtener(HOY.minusDays(366), HOY))
                    .isInstanceOf(SolicitudInvalidaException.class);
        }
    }

    // ------------------------------------------------------------------
    // Económica
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Dimensión económica")
    class Economica {

        private Turno t1;
        private Turno t2;
        private Turno t3;

        @BeforeEach
        void datos() {
            t1 = turno(sofia, limpieza, juan, DESDE, "10:00", "11:00", EstadoTurno.CONFIRMADO, "10000", MetodoPago.MERCADO_PAGO);
            t2 = turno(camila, manicuria, flor, DESDE.plusDays(1), "11:00", "11:45", EstadoTurno.FINALIZADO, "20000",
                    MetodoPago.TRANSFERENCIA);
            t3 = turno(sofia, limpieza, juan, DESDE.plusDays(8), "12:00", "13:00", EstadoTurno.CANCELADO, "5000",
                    MetodoPago.MERCADO_PAGO);
            t3.setCanceladoPor(CanceladoPor.CLIENTE);
            Turno reembolsado = turno(camila, manicuria, tomas, DESDE.plusDays(2), "09:00", "09:45",
                    EstadoTurno.CANCELADO, "8000", MetodoPago.MERCADO_PAGO);
            reembolsado.setCanceladoPor(CanceladoPor.EMPLEADO);
            reembolsado.setReembolsado(true);
            todos.addAll(List.of(t1, t2, t3, reembolsado));
            facturables.addAll(List.of(t1, t2, t3));
        }

        @Test
        void totalTicketPromedioYVariacionContraPeriodoAnterior() {
            when(turnoRepository.facturacionDeNegocioEntre(any(), any(), any())).thenReturn(new BigDecimal("25000"));

            var e = service.obtener(DESDE, HASTA).economica();

            assertThat(e.facturacionTotal()).isEqualByComparingTo("35000.00");
            assertThat(e.reservasFacturables()).isEqualTo(3);
            // Por reserva confirmada: (10000 + 20000) / 2; t3 (cancelado con retención) suma a la
            // facturación pero no al promedio.
            assertThat(e.ticketPromedio()).isEqualByComparingTo("15000.00");
            assertThat(e.facturacionPeriodoAnterior()).isEqualByComparingTo("25000.00");
            assertThat(e.variacionPorcentual()).isEqualByComparingTo("40.00");
        }

        @Test
        void variacionNegativa() {
            when(turnoRepository.facturacionDeNegocioEntre(any(), any(), any())).thenReturn(new BigDecimal("70000"));

            assertThat(service.obtener(DESDE, HASTA).economica().variacionPorcentual()).isEqualByComparingTo("-50.00");
        }

        @Test
        void periodoAnteriorEnCeroONuloDejaLaVariacionEnNull() {
            when(turnoRepository.facturacionDeNegocioEntre(any(), any(), any())).thenReturn(BigDecimal.ZERO);
            assertThat(service.obtener(DESDE, HASTA).economica().variacionPorcentual()).isNull();

            when(turnoRepository.facturacionDeNegocioEntre(any(), any(), any())).thenReturn(null);
            var e = service.obtener(DESDE, HASTA).economica();
            assertThat(e.variacionPorcentual()).isNull();
            assertThat(e.facturacionPeriodoAnterior()).isEqualByComparingTo("0");
        }

        @Test
        void desglosePorServicioEmpleadoYMedioDePago() {
            var e = service.obtener(DESDE, HASTA).economica();

            assertThat(e.porServicio()).extracting(s -> s.servicioNombre(), s -> s.total().toPlainString(), s -> s.cantidad())
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple("Manicuria", "20000.00", 1L),
                            org.assertj.core.groups.Tuple.tuple("Limpieza Facial", "15000.00", 2L));
            assertThat(e.porEmpleado()).extracting(x -> x.empleadoNombre()).containsExactly("Camila Rojas", "Sofia Mendez");
            assertThat(e.porMedioDePago().get(MetodoPago.MERCADO_PAGO).total()).isEqualByComparingTo("15000");
            assertThat(e.porMedioDePago().get(MetodoPago.MERCADO_PAGO).cantidad()).isEqualTo(2);
            assertThat(e.porMedioDePago().get(MetodoPago.TRANSFERENCIA).total()).isEqualByComparingTo("20000");
        }

        @Test
        void balanceRetenidoPorClientesVsReembolsadoPorEmergencias() {
            var b = service.obtener(DESDE, HASTA).economica().balanceCancelaciones();

            assertThat(b.retenidoPorCancelacionesCliente()).isEqualByComparingTo("5000");
            assertThat(b.cantidadRetenidas()).isEqualTo(1);
            assertThat(b.reembolsadoPorEmergencias()).isEqualByComparingTo("8000");
            assertThat(b.cantidadReembolsadas()).isEqualTo(1);
            assertThat(b.balanceNeto()).isEqualByComparingTo("-3000");
        }

        @Test
        void seriesDiariaSemanalYMensualCompletasConPeriodosEnCero() {
            var e = service.obtener(DESDE, HASTA).economica();

            assertThat(e.porDia()).hasSize(10);
            assertThat(e.porDia().get(0).total()).isEqualByComparingTo("10000");
            assertThat(e.porDia().get(3).total()).isEqualByComparingTo("0");
            assertThat(e.porDia().get(3).cantidad()).isZero();
            assertThat(e.porSemana()).extracting(s -> s.periodo())
                    .containsExactly(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 7));
            assertThat(e.porSemana().get(0).total()).isEqualByComparingTo("30000");
            assertThat(e.porSemana().get(1).total()).isEqualByComparingTo("5000");
            assertThat(e.porMes()).hasSize(1);
            assertThat(e.porMes().get(0).periodo()).isEqualTo(DESDE);
            assertThat(e.porMes().get(0).total()).isEqualByComparingTo("35000");
        }
    }

    // ------------------------------------------------------------------
    // Operativa
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Dimensión operativa")
    class Operativa {

        @Test
        void conteoPorEstadoYTasasExcluyendoCheckoutsYExpirados() {
            Turno confirmado = turno(sofia, limpieza, juan, DESDE, "10:00", "11:00", EstadoTurno.CONFIRMADO, "1", MetodoPago.MERCADO_PAGO);
            Turno finalizado = turno(sofia, limpieza, flor, DESDE, "11:00", "12:00", EstadoTurno.FINALIZADO, "1", MetodoPago.MERCADO_PAGO);
            Turno reprogramado = turno(sofia, limpieza, juan, DESDE, "12:00", "13:00", EstadoTurno.REPROGRAMADO, "1", MetodoPago.MERCADO_PAGO);
            Turno canceladoCliente = turno(camila, manicuria, tomas, DESDE, "10:00", "10:45", EstadoTurno.CANCELADO, "1", MetodoPago.MERCADO_PAGO);
            canceladoCliente.setCanceladoPor(CanceladoPor.CLIENTE);
            canceladoCliente.setMotivoCancelacion("Viaje");
            Turno pendiente = turno(camila, manicuria, tomas, DESDE, "11:00", "11:45", EstadoTurno.PENDIENTE_PAGO, "1", null);
            Turno expirado = turno(camila, manicuria, tomas, DESDE, "12:00", "12:45", EstadoTurno.CANCELADO, "1", null);
            expirado.setCanceladoPor(CanceladoPor.SISTEMA_EXPIRACION);
            todos.addAll(List.of(confirmado, finalizado, reprogramado, canceladoCliente, pendiente, expirado));

            var o = service.obtener(DESDE, HASTA).operativa();

            assertThat(o.totalTurnos()).isEqualTo(4);
            assertThat(o.porEstado()).containsOnlyKeys(EstadoTurno.CONFIRMADO, EstadoTurno.EN_CURSO,
                    EstadoTurno.FINALIZADO, EstadoTurno.REPROGRAMADO, EstadoTurno.CANCELADO);
            assertThat(o.porEstado().get(EstadoTurno.CANCELADO).cantidad()).isEqualTo(1);
            assertThat(o.porEstado().get(EstadoTurno.CANCELADO).porcentaje()).isEqualByComparingTo("25.00");
            assertThat(o.porEstado().get(EstadoTurno.EN_CURSO).cantidad()).isZero();
            assertThat(o.tasaCancelacion()).isEqualByComparingTo("25.00");
            assertThat(o.tasaReprogramacion()).isEqualByComparingTo("25.00");
        }

        @Test
        void rankingDeMotivosIncluyeTurnosEnEsperaDeDecision() {
            Turno cancelado = turno(sofia, limpieza, juan, DESDE, "10:00", "11:00", EstadoTurno.CANCELADO, "1", MetodoPago.MERCADO_PAGO);
            cancelado.setCanceladoPor(CanceladoPor.EMPLEADO);
            cancelado.setReembolsado(true);
            cancelado.setMotivoCancelacion("Fiebre");
            Turno espera = turno(sofia, limpieza, flor, DESDE.plusDays(1), "10:00", "11:00", EstadoTurno.CONFIRMADO, "1", MetodoPago.MERCADO_PAGO);
            espera.setCanceladoPor(CanceladoPor.EMPLEADO);
            espera.setMotivoCancelacion("Fiebre");
            Turno cliente = turno(camila, manicuria, tomas, DESDE, "10:00", "10:45", EstadoTurno.CANCELADO, "1", MetodoPago.MERCADO_PAGO);
            cliente.setCanceladoPor(CanceladoPor.CLIENTE);
            cliente.setMotivoCancelacion("Viaje");
            todos.addAll(List.of(cancelado, espera, cliente));

            var o = service.obtener(DESDE, HASTA).operativa();

            assertThat(o.esperandoDecisionCliente()).isEqualTo(1);
            assertThat(o.rankingMotivosCancelacion()).extracting(m -> m.motivo(), m -> m.cantidad())
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("Fiebre", 2L),
                            org.assertj.core.groups.Tuple.tuple("Viaje", 1L));
        }

        @Test
        void demandaPorHoraYDiaSinContarReprogramados() {
            todos.add(turno(sofia, limpieza, juan, DESDE, "10:00", "11:00", EstadoTurno.CONFIRMADO, "1", MetodoPago.MERCADO_PAGO));
            todos.add(turno(camila, manicuria, flor, DESDE, "10:30", "11:15", EstadoTurno.FINALIZADO, "1", MetodoPago.MERCADO_PAGO));
            todos.add(turno(sofia, limpieza, juan, DESDE.plusDays(1), "15:00", "16:00", EstadoTurno.REPROGRAMADO, "1", MetodoPago.MERCADO_PAGO));

            var o = service.obtener(DESDE, HASTA).operativa();

            assertThat(o.demandaPorHora()).extracting(d -> d.hora(), d -> d.cantidad())
                    .containsExactly(org.assertj.core.groups.Tuple.tuple(10, 2L));
            assertThat(o.demandaPorDiaSemana()).hasSize(7);
            assertThat(o.demandaPorDiaSemana().get(DayOfWeek.TUESDAY.ordinal()).cantidad()).isEqualTo(2);
            assertThat(o.demandaPorDiaSemana().get(DayOfWeek.WEDNESDAY.ordinal()).cantidad()).isZero();
        }

        @Test
        void ocupacionUneFranjasSuperpuestasYEvitaDivisionPorCero() {
            int martes = DayOfWeek.TUESDAY.getValue();
            when(agendaRepository.findDeNegocio(negocio.getId())).thenReturn(List.of(
                    Fixtures.franja(negocio, sofia, limpieza, martes, "09:00", "13:00", 0, null),
                    Fixtures.franja(negocio, sofia, null, martes, "11:00", "15:00", 0, null)));
            todos.add(turno(sofia, limpieza, juan, DESDE, "10:00", "11:00", EstadoTurno.CONFIRMADO, "1", MetodoPago.MERCADO_PAGO));
            todos.add(turno(sofia, limpieza, flor, DESDE.plusDays(7), "11:00", "12:00", EstadoTurno.FINALIZADO, "1", MetodoPago.MERCADO_PAGO));
            Turno noOcupa = turno(sofia, limpieza, tomas, DESDE, "12:00", "13:00", EstadoTurno.CANCELADO, "1", MetodoPago.MERCADO_PAGO);
            noOcupa.setCanceladoPor(CanceladoPor.CLIENTE);
            todos.add(noOcupa);
            todos.add(turno(camila, manicuria, juan, DESDE, "10:00", "10:45", EstadoTurno.CONFIRMADO, "1", MetodoPago.MERCADO_PAGO));

            List<OcupacionEmpleado> ocupacion = service.obtener(DESDE, HASTA).operativa().ocupacionPorEmpleado();

            assertThat(ocupacion).extracting(OcupacionEmpleado::empleadoNombre).containsExactly("Camila Rojas", "Sofia Mendez");
            OcupacionEmpleado c = ocupacion.get(0);
            assertThat(c.minutosReservados()).isEqualTo(45);
            assertThat(c.minutosDisponibles()).isZero();
            assertThat(c.tasaOcupacion()).isNull();
            OcupacionEmpleado s = ocupacion.get(1);
            // 09:00-15:00 = 360 min por martes x 2 martes (01/12 y 08/12)
            assertThat(s.minutosDisponibles()).isEqualTo(720);
            assertThat(s.minutosReservados()).isEqualTo(120);
            assertThat(s.tasaOcupacion()).isEqualByComparingTo("16.67");
        }
    }

    // ------------------------------------------------------------------
    // Clientes
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Crecimiento de clientes")
    class Clientes {

        @Test
        void nuevosRecurrentesRetencionYTops() {
            Turno a = turno(sofia, limpieza, juan, DESDE, "10:00", "11:00", EstadoTurno.FINALIZADO, "10000", MetodoPago.MERCADO_PAGO);
            Turno b = turno(sofia, limpieza, juan, DESDE.plusDays(1), "10:00", "11:00", EstadoTurno.CONFIRMADO, "10000", MetodoPago.MERCADO_PAGO);
            Turno c = turno(camila, manicuria, flor, DESDE.plusDays(2), "10:00", "10:45", EstadoTurno.CONFIRMADO, "30000", MetodoPago.TRANSFERENCIA);
            Turno reprogramado = turno(camila, manicuria, tomas, DESDE, "10:00", "10:45", EstadoTurno.REPROGRAMADO, "5000", MetodoPago.MERCADO_PAGO);
            todos.addAll(List.of(a, b, c, reprogramado));
            facturables.addAll(List.of(a, b, c));
            when(clienteNegocioRepository.findCarteraDeNegocio(negocio.getId())).thenReturn(List.of(
                    vinculo(juan, "2026-11-01T10:00:00-03:00"),
                    vinculo(flor, "2026-12-03T10:00:00-03:00"),
                    vinculo(tomas, "2026-12-01T10:00:00-03:00")));
            when(turnoRepository.contarFinalizadosPorCliente(negocio.getId())).thenReturn(List.of(
                    conteo(juan.getId(), 2), conteo(flor.getId(), 1), conteo(UUID.randomUUID(), 7)));

            var cl = service.obtener(DESDE, HASTA).clientes();

            assertThat(cl.clientesAtendidos()).isEqualTo(2);
            assertThat(cl.nuevos()).isEqualTo(1);
            assertThat(cl.recurrentes()).isEqualTo(1);
            assertThat(cl.clientesEnCartera()).isEqualTo(3);
            assertThat(cl.clientesRetenidos()).isEqualTo(1);
            assertThat(cl.tasaRetencion()).isEqualByComparingTo("33.33");
            assertThat(cl.topPorFrecuencia()).extracting(t -> t.nombre(), t -> t.turnos())
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("Juan Perez", 2L),
                            org.assertj.core.groups.Tuple.tuple("Flor Diaz", 1L));
            assertThat(cl.topPorGasto()).extracting(t -> t.nombre()).containsExactly("Flor Diaz", "Juan Perez");
            assertThat(cl.topPorGasto().get(0).gastoTotal()).isEqualByComparingTo("30000");
        }

        @Test
        void clienteAnonimizadoApareceComoUsuarioAnonimizadoEnLosTops() {
            Cliente anonimo = Fixtures.cliente("Nombre Real", true);
            Turno t = turno(sofia, limpieza, anonimo, DESDE, "10:00", "11:00", EstadoTurno.FINALIZADO, "10000", MetodoPago.MERCADO_PAGO);
            todos.add(t);
            facturables.add(t);

            var cl = service.obtener(DESDE, HASTA).clientes();

            assertThat(cl.topPorFrecuencia()).extracting(x -> x.nombre()).containsExactly("Usuario Anonimizado");
            assertThat(cl.nuevos()).isEqualTo(1);
        }
    }

    // ------------------------------------------------------------------
    // Sin datos: división por cero
    // ------------------------------------------------------------------

    @Test
    void sinDatosNoDividePorCero() {
        MetricasAdminResponse r = service.obtener(DESDE, HASTA);

        assertThat(r.economica().facturacionTotal()).isEqualByComparingTo("0");
        assertThat(r.economica().ticketPromedio()).isEqualByComparingTo("0.00");
        assertThat(r.economica().variacionPorcentual()).isNull();
        assertThat(r.operativa().totalTurnos()).isZero();
        assertThat(r.operativa().tasaCancelacion()).isNull();
        assertThat(r.operativa().tasaReprogramacion()).isNull();
        assertThat(r.operativa().porEstado().get(EstadoTurno.CONFIRMADO).porcentaje()).isNull();
        assertThat(r.operativa().ocupacionPorEmpleado()).isEmpty();
        assertThat(r.clientes().tasaRetencion()).isNull();
        assertThat(r.clientes().clientesAtendidos()).isZero();
        assertThat(r.generadoEn().toInstant()).isEqualTo(CLOCK.instant());
    }

    @Nested
    class Helpers {

        @Test
        void minutosUnionDeFranjas() {
            assertThat(MetricasAdminService.minutosUnion(List.of(new int[] {540, 780}, new int[] {660, 900}))).isEqualTo(360);
            assertThat(MetricasAdminService.minutosUnion(List.of(new int[] {700, 760}, new int[] {540, 600}))).isEqualTo(120);
            assertThat(MetricasAdminService.minutosUnion(List.of(new int[] {540, 600}, new int[] {600, 660}))).isEqualTo(120);
            assertThat(MetricasAdminService.minutosUnion(List.of(new int[] {540, 900}, new int[] {600, 660}))).isEqualTo(360);
            assertThat(MetricasAdminService.minutosUnion(List.of(new int[] {0, 60}))).isEqualTo(60);
            assertThat(MetricasAdminService.minutosUnion(List.of())).isZero();
        }

        @Test
        void porcentajeConDosDecimalesYNullSiElTotalEsCero() {
            assertThat(MetricasAdminService.porcentaje(1, 3)).isEqualByComparingTo("33.33");
            assertThat(MetricasAdminService.porcentaje(2, 3)).isEqualByComparingTo("66.67");
            assertThat(MetricasAdminService.porcentaje(5, 0)).isNull();
        }

        @Test
        void turnoRealExcluyePendientesYExpirados() {
            Turno t = turno(sofia, limpieza, juan, DESDE, "10:00", "11:00", EstadoTurno.PENDIENTE_PAGO, "1", null);
            assertThat(MetricasAdminService.esReal(t)).isFalse();
            t.setEstado(EstadoTurno.CANCELADO);
            t.setCanceladoPor(CanceladoPor.SISTEMA_EXPIRACION);
            assertThat(MetricasAdminService.esReal(t)).isFalse();
            t.setCanceladoPor(CanceladoPor.CLIENTE);
            assertThat(MetricasAdminService.esReal(t)).isTrue();
        }
    }

    @Test
    void usaSiempreElNegocioDelJwt() {
        service.obtener(DESDE, HASTA);
        verify(turnoRepository).findDeNegocioEntreFechas(eq(negocio.getId()), any(), any());
    }
}
