package com.milo.repository;

import static com.milo.support.SeedIds.*;
import static com.milo.support.TurnoSql.turno;
import static org.assertj.core.api.Assertions.assertThat;

import com.milo.config.ClockConfig;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.EstadoTurno;
import com.milo.repository.projection.ConteoPorCliente;
import com.milo.repository.projection.ConteoPorEstado;
import com.milo.repository.projection.ConteoPorNegocio;
import com.milo.repository.projection.MontoPorNegocio;
import com.milo.repository.projection.ResumenTurnosCliente;
import com.milo.support.IntegracionTestBase;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consultas JPQL de {@link TurnoRepository} ejecutadas contra PostgreSQL 19 real (Flyway V1-V4 +
 * seed). Cada test inserta sus filas con SQL y hace rollback al terminar.
 */
@Transactional
@DisplayName("TurnoRepository contra PostgreSQL real")
class TurnoRepositoryIT extends IntegracionTestBase {

    @Autowired
    TurnoRepository turnoRepository;

    /** Fecha futura sin turnos del seed (miércoles, dentro de la agenda de Sofía). */
    LocalDate dia;

    /** Instante de referencia sin nanos (timestamptz guarda microsegundos). */
    OffsetDateTime t0;

    @BeforeEach
    void preparar() {
        dia = hoy().plusDays(20).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));
        t0 = OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).truncatedTo(ChronoUnit.SECONDS);
    }

    @Nested
    @DisplayName("findBloqueantes (disponibilidad)")
    class FindBloqueantes {

        @Test
        void pendienteConBloqueoQueVenceExactamenteAhoraTodaviaBloquea() {
            UUID id = turno(jdbc).fecha(dia).estado("PENDIENTE_PAGO").metodoPago(null).bloqueo(t0).insertar();

            assertThat(ids(turnoRepository.findBloqueantes(NEGOCIO_BELGRANO, List.of(SOFIA_EMPLEADO), dia, t0)))
                    .containsExactly(id);
        }

        @Test
        void pendienteConBloqueoVencidoUnSegundoAntesNoBloquea() {
            turno(jdbc).fecha(dia).estado("PENDIENTE_PAGO").metodoPago(null).bloqueo(t0.minusSeconds(1)).insertar();

            assertThat(turnoRepository.findBloqueantes(NEGOCIO_BELGRANO, List.of(SOFIA_EMPLEADO), dia, t0)).isEmpty();
        }

        @Test
        void activosBloqueanYCanceladosOReprogramadosNo() {
            UUID confirmado = turno(jdbc).fecha(dia).horario(LocalTime.of(9, 0), LocalTime.of(10, 0)).insertar();
            UUID enCurso = turno(jdbc).fecha(dia).estado("EN_CURSO").horario(LocalTime.of(10, 0), LocalTime.of(11, 0))
                    .insertar();
            UUID finalizado = turno(jdbc).fecha(dia).estado("FINALIZADO")
                    .horario(LocalTime.of(11, 0), LocalTime.of(12, 0)).insertar();
            turno(jdbc).fecha(dia).estado("CANCELADO").cancelado("CLIENTE", "x")
                    .horario(LocalTime.of(12, 0), LocalTime.of(13, 0)).insertar();
            turno(jdbc).fecha(dia).estado("REPROGRAMADO").horario(LocalTime.of(13, 0), LocalTime.of(14, 0)).insertar();

            assertThat(ids(turnoRepository.findBloqueantes(NEGOCIO_BELGRANO, List.of(SOFIA_EMPLEADO), dia, t0)))
                    .containsExactlyInAnyOrder(confirmado, enCurso, finalizado);
        }

        @Test
        void filtraPorNegocioEmpleadoYFecha() {
            UUID deSofia = turno(jdbc).fecha(dia).insertar();
            turno(jdbc).fecha(dia).empleado(CAMILA_EMPLEADO).servicio(SRV_MANICURIA).insertar();
            turno(jdbc).fecha(dia.plusDays(1)).insertar();

            assertThat(ids(turnoRepository.findBloqueantes(NEGOCIO_BELGRANO, List.of(SOFIA_EMPLEADO), dia, t0)))
                    .containsExactly(deSofia);
            // Aislamiento multi-tenant: el mismo empleado consultado desde otro negocio no devuelve nada.
            assertThat(turnoRepository.findBloqueantes(NEGOCIO_BARBERIA, List.of(SOFIA_EMPLEADO), dia, t0)).isEmpty();
        }
    }

    @Nested
    @DisplayName("bloquearPendientesVencidos (scheduler, bloqueo_expira_en < ahora)")
    class PendientesVencidos {

        @Test
        void soloDevuelvePendientesConBloqueoEstrictamenteAnterior() {
            UUID vencido = turno(jdbc).fecha(dia).estado("PENDIENTE_PAGO").metodoPago(null)
                    .horario(LocalTime.of(9, 0), LocalTime.of(10, 0)).bloqueo(t0.minusSeconds(1)).insertar();
            UUID venceAhora = turno(jdbc).fecha(dia).estado("PENDIENTE_PAGO").metodoPago(null)
                    .horario(LocalTime.of(10, 0), LocalTime.of(11, 0)).bloqueo(t0).insertar();
            UUID vigente = turno(jdbc).fecha(dia).estado("PENDIENTE_PAGO").metodoPago(null)
                    .horario(LocalTime.of(11, 0), LocalTime.of(12, 0)).bloqueo(t0.plusMinutes(15)).insertar();
            UUID confirmadoConBloqueoViejo = turno(jdbc).fecha(dia).horario(LocalTime.of(12, 0), LocalTime.of(13, 0))
                    .bloqueo(t0.minusDays(1)).insertar();

            List<UUID> resultado = ids(turnoRepository.bloquearPendientesVencidos(t0));

            assertThat(resultado).contains(vencido).doesNotContain(venceAhora, vigente, confirmadoConBloqueoViejo);
        }
    }

    @Nested
    @DisplayName("Criterio FACTURABLE y métricas")
    class Facturable {

        @Test
        void facturacionDelSeedSumaPagadosYCanceladoPorClienteSinReembolso() {
            // Belgrano: TRN-101 (28.500) + TRN-102 (18.000) + TRN-103 (22.000).
            assertThat(turnoRepository.facturacionBrutaDeNegocio(NEGOCIO_BELGRANO)).isEqualByComparingTo("68500");
            // Barbería: TRN-104 (16.500) + TRN-105 cancelado por el cliente, retenido (12.000).
            assertThat(turnoRepository.facturacionBrutaDeNegocio(NEGOCIO_BARBERIA)).isEqualByComparingTo("28500");
            assertThat(turnoRepository.facturacionBrutaDeNegocio(NEGOCIO_KINESIO)).isEqualByComparingTo("0");
            assertThat(turnoRepository.facturacionBrutaGlobal()).isEqualByComparingTo("97000");

            Map<UUID, BigDecimal> porNegocio = turnoRepository.facturacionBrutaPorNegocio().stream()
                    .collect(Collectors.toMap(MontoPorNegocio::getNegocioId, MontoPorNegocio::getTotal));
            assertThat(porNegocio).containsOnlyKeys(NEGOCIO_BELGRANO, NEGOCIO_BARBERIA);
            assertThat(porNegocio.get(NEGOCIO_BELGRANO)).isEqualByComparingTo("68500");
        }

        @Test
        void excluyeReembolsadosReprogramadosPendientesYExpirados() {
            BigDecimal antes = turnoRepository.facturacionBrutaDeNegocio(NEGOCIO_BELGRANO);

            // No suman:
            turno(jdbc).fecha(dia).estado("CANCELADO").cancelado("EMPLEADO", "Imprevisto").reembolsado(true)
                    .monto("1000").horario(LocalTime.of(9, 0), LocalTime.of(10, 0)).insertar();
            turno(jdbc).fecha(dia).estado("REPROGRAMADO").monto("2000")
                    .horario(LocalTime.of(10, 0), LocalTime.of(11, 0)).insertar();
            turno(jdbc).fecha(dia).estado("PENDIENTE_PAGO").metodoPago(null).bloqueo(t0.plusMinutes(10)).monto("4000")
                    .horario(LocalTime.of(11, 0), LocalTime.of(12, 0)).insertar();
            turno(jdbc).fecha(dia).estado("CANCELADO").metodoPago(null)
                    .cancelado("SISTEMA_EXPIRACION", "Vencido").monto("8000")
                    .horario(LocalTime.of(12, 0), LocalTime.of(13, 0)).insertar();
            // Suman: confirmado esperando decisión del cliente (dinero retenido) y cancelado por el cliente.
            turno(jdbc).fecha(dia).estado("CONFIRMADO").cancelado("EMPLEADO", "Imprevisto").monto("16000")
                    .horario(LocalTime.of(13, 0), LocalTime.of(14, 0)).insertar();
            turno(jdbc).fecha(dia).estado("CANCELADO").cancelado("CLIENTE", "Sin reprogramar").monto("32000")
                    .horario(LocalTime.of(14, 0), LocalTime.of(15, 0)).insertar();

            assertThat(turnoRepository.facturacionBrutaDeNegocio(NEGOCIO_BELGRANO))
                    .isEqualByComparingTo(antes.add(new BigDecimal("48000")));
            assertThat(turnoRepository.facturacionDeNegocioEntre(NEGOCIO_BELGRANO, dia, dia))
                    .isEqualByComparingTo("48000");
            assertThat(turnoRepository.findFacturablesDeNegocioEntre(NEGOCIO_BELGRANO, dia, dia))
                    .extracting(t -> t.getMontoArs().stripTrailingZeros().toPlainString())
                    .containsExactly("16000", "32000");
        }

        @Test
        void conteosPorEstadoYProcesadosDelSeed() {
            Map<EstadoTurno, Long> belgrano = turnoRepository.contarPorEstadoDeNegocio(NEGOCIO_BELGRANO).stream()
                    .collect(Collectors.toMap(ConteoPorEstado::getEstado, ConteoPorEstado::getTotal));
            assertThat(belgrano).containsExactlyInAnyOrderEntriesOf(Map.of(
                    EstadoTurno.CONFIRMADO, 1L, EstadoTurno.EN_CURSO, 1L, EstadoTurno.FINALIZADO, 1L));

            Map<UUID, Long> procesados = turnoRepository.contarProcesadosPorNegocio().stream()
                    .collect(Collectors.toMap(ConteoPorNegocio::getNegocioId, ConteoPorNegocio::getTotal));
            assertThat(procesados).containsExactlyInAnyOrderEntriesOf(Map.of(
                    NEGOCIO_BELGRANO, 3L, NEGOCIO_BARBERIA, 2L));

            Map<EstadoTurno, Long> global = turnoRepository.contarPorEstado().stream()
                    .collect(Collectors.toMap(ConteoPorEstado::getEstado, ConteoPorEstado::getTotal));
            assertThat(global).containsExactlyInAnyOrderEntriesOf(Map.of(EstadoTurno.CONFIRMADO, 2L,
                    EstadoTurno.EN_CURSO, 1L, EstadoTurno.FINALIZADO, 1L, EstadoTurno.CANCELADO, 1L));
        }

        @Test
        void finalizadosPorClienteParaLaRetencion() {
            turno(jdbc).fecha(hoy().minusDays(10)).cliente(TOMAS_CLIENTE).estado("FINALIZADO").insertar();

            Map<UUID, Long> finalizados = turnoRepository.contarFinalizadosPorCliente(NEGOCIO_BELGRANO).stream()
                    .collect(Collectors.toMap(ConteoPorCliente::getClienteId, ConteoPorCliente::getTotal));

            assertThat(finalizados).containsExactlyEntriesOf(Map.of(TOMAS_CLIENTE, 2L));
        }

        @Test
        void resumenDeCarteraExcluyeCheckoutsPendientesYExpirados() {
            turno(jdbc).fecha(dia).cliente(FLOR_CLIENTE).estado("PENDIENTE_PAGO").metodoPago(null)
                    .bloqueo(t0.plusMinutes(5)).horario(LocalTime.of(9, 0), LocalTime.of(10, 0)).insertar();
            turno(jdbc).fecha(dia.plusDays(7)).cliente(FLOR_CLIENTE).estado("CANCELADO").metodoPago(null)
                    .cancelado("SISTEMA_EXPIRACION", "Vencido").insertar();

            Map<UUID, ResumenTurnosCliente> resumen = turnoRepository.resumirPorCliente(NEGOCIO_BELGRANO).stream()
                    .collect(Collectors.toMap(ResumenTurnosCliente::getClienteId, Function.identity()));

            assertThat(resumen.get(FLOR_CLIENTE).getTotalTurnos()).isEqualTo(1L);
            assertThat(resumen.get(FLOR_CLIENTE).getUltimoTurno()).isNotEqualTo(dia);
            assertThat(resumen).containsOnlyKeys(JUAN_CLIENTE, FLOR_CLIENTE, TOMAS_CLIENTE);
        }
    }

    @Nested
    @DisplayName("contarPendientesVigentesDeCliente (límite de checkouts abiertos)")
    class ContarPendientesVigentes {

        @Test
        void cuentaSoloPendientesDelClienteConBloqueoVigenteIncluidoElQueVenceExactamenteAhora() {
            turno(jdbc).fecha(dia).cliente(FLOR_CLIENTE).estado("PENDIENTE_PAGO").metodoPago(null)
                    .bloqueo(t0.plusMinutes(15)).horario(LocalTime.of(9, 0), LocalTime.of(10, 0)).insertar();
            turno(jdbc).fecha(dia).cliente(FLOR_CLIENTE).estado("PENDIENTE_PAGO").metodoPago(null)
                    .bloqueo(t0).horario(LocalTime.of(10, 0), LocalTime.of(11, 0)).insertar();
            // No cuentan: vencido por un segundo, de otro cliente, ya confirmado o cancelado por expiración.
            turno(jdbc).fecha(dia).cliente(FLOR_CLIENTE).estado("PENDIENTE_PAGO").metodoPago(null)
                    .bloqueo(t0.minusSeconds(1)).horario(LocalTime.of(11, 0), LocalTime.of(12, 0)).insertar();
            turno(jdbc).fecha(dia).cliente(TOMAS_CLIENTE).estado("PENDIENTE_PAGO").metodoPago(null)
                    .bloqueo(t0.plusMinutes(15)).horario(LocalTime.of(12, 0), LocalTime.of(13, 0)).insertar();
            turno(jdbc).fecha(dia).cliente(FLOR_CLIENTE).horario(LocalTime.of(13, 0), LocalTime.of(14, 0))
                    .insertar();
            turno(jdbc).fecha(dia).cliente(FLOR_CLIENTE).estado("CANCELADO").metodoPago(null)
                    .bloqueo(t0.plusMinutes(15)).cancelado("SISTEMA_EXPIRACION", "Vencido")
                    .horario(LocalTime.of(14, 0), LocalTime.of(15, 0)).insertar();

            assertThat(turnoRepository.contarPendientesVigentesDeCliente(FLOR_CLIENTE, t0)).isEqualTo(2L);
            assertThat(turnoRepository.contarPendientesVigentesDeCliente(TOMAS_CLIENTE, t0)).isEqualTo(1L);
            assertThat(turnoRepository.contarPendientesVigentesDeCliente(JUAN_CLIENTE, t0)).isZero();
        }
    }

    @Nested
    @DisplayName("Candidatos al recordatorio de 48 hs")
    class CandidatosRecordatorio {

        @Test
        void soloConfirmadosSinCancelacionPorEmergenciaPendiente() {
            UUID confirmado = turno(jdbc).fecha(dia).horario(LocalTime.of(9, 0), LocalTime.of(10, 0)).insertar();
            UUID esperandoDecision = turno(jdbc).fecha(dia).cancelado("EMPLEADO", "Imprevisto del prestador")
                    .horario(LocalTime.of(10, 0), LocalTime.of(11, 0)).insertar();
            UUID pendiente = turno(jdbc).fecha(dia).estado("PENDIENTE_PAGO").metodoPago(null)
                    .bloqueo(t0.plusMinutes(15)).horario(LocalTime.of(11, 0), LocalTime.of(12, 0)).insertar();
            UUID cancelado = turno(jdbc).fecha(dia).estado("CANCELADO").cancelado("CLIENTE", "x")
                    .horario(LocalTime.of(12, 0), LocalTime.of(13, 0)).insertar();
            UUID otroNegocio = turno(jdbc).fecha(dia).negocio(NEGOCIO_BARBERIA).empleado(LUCAS_EMPLEADO)
                    .servicio(SRV_CORTE_CLASICO).insertar();
            UUID fueraDeRango = turno(jdbc).fecha(dia.plusDays(1)).insertar();

            assertThat(ids(turnoRepository.findCandidatosRecordatorio(dia, dia)))
                    .containsExactlyInAnyOrder(confirmado, otroNegocio)
                    .doesNotContain(esperandoDecision, pendiente, cancelado, fueraDeRango);
            assertThat(ids(turnoRepository.findCandidatosRecordatorioDeNegocio(NEGOCIO_BELGRANO, dia, dia)))
                    .containsExactly(confirmado);
        }
    }

    @Nested
    @DisplayName("Mis Turnos y vistas por rol")
    class MisTurnos {

        @Test
        void misTurnosDelClienteDeTodosLosNegociosMasRecientesPrimero() {
            List<Turno> turnos = turnoRepository.findDeCliente(JUAN_CLIENTE);

            assertThat(turnos).extracting(Turno::getCodigoReserva).containsExactly("TRN-104", "TRN-101");
            // join fetch: negocio, servicio y empleado accesibles sin consultas adicionales.
            assertThat(turnos.get(0).getNegocio().getNombre()).isEqualTo("Barbería & Club Norte");
            assertThat(turnos.get(1).getServicio().getNombre()).isEqualTo("Limpieza Facial Profunda");
        }

        @Test
        void detalleDeUnTurnoAjenoNoSeEncuentra() {
            assertThat(turnoRepository.findConDetalleByIdAndClienteId(TRN_101, JUAN_CLIENTE)).isPresent();
            assertThat(turnoRepository.findConDetalleByIdAndClienteId(TRN_101, FLOR_CLIENTE)).isEmpty();
            assertThat(turnoRepository.findConDetalleByIdAndNegocioId(TRN_101, NEGOCIO_BARBERIA)).isEmpty();
            assertThat(turnoRepository.bloquearDeNegocio(TRN_101, NEGOCIO_BARBERIA)).isEmpty();
            assertThat(turnoRepository.bloquearDeCliente(TRN_101, TOMAS_CLIENTE)).isEmpty();
        }

        @Test
        void agendaDelEmpleadoSoloIncluyeSusTurnosDelNegocio() {
            LocalDate desde = hoy().minusDays(5);
            LocalDate hasta = hoy().plusDays(5);

            assertThat(turnoRepository.findDeEmpleadoEntreFechas(NEGOCIO_BELGRANO, SOFIA_EMPLEADO, desde, hasta))
                    .extracting(Turno::getCodigoReserva).containsExactly("TRN-103", "TRN-101");
            assertThat(turnoRepository.findDeNegocioEntreFechas(NEGOCIO_BARBERIA, desde, hasta))
                    .extracting(Turno::getCodigoReserva).containsExactly("TRN-105", "TRN-104");
        }

        @Test
        void historialDeClienteEnLaCarteraFiltradoPorNegocio() {
            assertThat(turnoRepository.findHistorialDeCliente(NEGOCIO_BELGRANO, TOMAS_CLIENTE))
                    .extracting(Turno::getCodigoReserva).containsExactly("TRN-103");
            assertThat(turnoRepository.findHistorialDeCliente(NEGOCIO_BARBERIA, TOMAS_CLIENTE))
                    .extracting(Turno::getCodigoReserva).containsExactly("TRN-105");
        }

        @Test
        void noTerminalesDelClienteParaLaSupresion() {
            assertThat(turnoRepository.bloquearNoTerminalesDeCliente(JUAN_CLIENTE)).extracting(Turno::getCodigoReserva)
                    .containsExactlyInAnyOrder("TRN-101", "TRN-104");
            assertThat(turnoRepository.bloquearNoTerminalesDeCliente(TOMAS_CLIENTE)).isEmpty();
            assertThat(turnoRepository.countByClienteId(TOMAS_CLIENTE)).isEqualTo(2);
        }
    }

    private static List<UUID> ids(List<Turno> turnos) {
        return turnos.stream().map(Turno::getId).toList();
    }
}
