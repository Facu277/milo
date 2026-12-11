package com.milo.service;

import static com.milo.support.SeedIds.*;
import static com.milo.support.TurnoSql.turno;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.milo.config.ClockConfig;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.dto.pago.PagoMercadoPagoRequest;
import com.milo.dto.pago.ResultadoPagoSimulado;
import com.milo.dto.turno.ReservaRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.exception.BloqueoExpiradoException;
import com.milo.support.IntegracionTestBase;
import jakarta.persistence.EntityManager;
import java.sql.Time;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/**
 * Flujo del motor de turnos contra PostgreSQL: lo que se PERSISTE al reservar (fecha, hora,
 * bloqueo de 15 min respecto del reloj de la base), la liberación de vencidos y el rechazo del
 * pago con el bloqueo expirado.
 */
@Transactional
@DisplayName("TurnoService + PagoSimuladoService sobre PostgreSQL real")
class TurnoServiceIT extends IntegracionTestBase {

    @Autowired
    TurnoService turnoService;

    @Autowired
    PagoSimuladoService pagoService;

    @Autowired
    AgendaService agendaService;

    /** Los cambios hechos por Hibernate se vuelcan antes de verificarlos con SQL plano. */
    @Autowired
    EntityManager entityManager;

    LocalDate miercoles;

    @BeforeEach
    void preparar() {
        miercoles = hoy().plusWeeks(6).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));
        autenticarComo(cliente(JUAN_CLIENTE, EMAIL_JUAN));
    }

    @Test
    void laReservaPersisteFechaHoraYBloqueoDe15MinutosSinCorrimientoHorario() {
        TurnoResponse reserva = turnoService.iniciarReserva(
                new ReservaRequest(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL, SOFIA_EMPLEADO, miercoles, LocalTime.of(9, 0)));

        Map<String, Object> fila = jdbc.queryForMap("select fecha, hora_inicio, hora_fin, estado, metodo_pago, lugar, "
                + "monto_ars, extract(epoch from (bloqueo_expira_en - now())) as segundos_restantes "
                + "from turnos where id = ?", reserva.id());

        // Valores tal como quedan en la base (no como los relee Hibernate).
        assertThat(((java.sql.Date) fila.get("fecha")).toLocalDate()).isEqualTo(miercoles);
        assertThat(((Time) fila.get("hora_inicio")).toLocalTime()).isEqualTo(LocalTime.of(9, 0));
        assertThat(((Time) fila.get("hora_fin")).toLocalTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(fila.get("estado")).isEqualTo("PENDIENTE_PAGO");
        assertThat(fila.get("metodo_pago")).isNull();
        assertThat(fila.get("lugar")).isEqualTo("Av. Cabildo 2140, Piso 2, CABA, Argentina");
        // now() de PostgreSQL es el inicio de la transacción del test: 15 min con margen.
        double segundos = ((Number) fila.get("segundos_restantes")).doubleValue();
        assertThat(segundos).isBetween(14 * 60.0, 15 * 60.0 + 30);
    }

    @Test
    void duracionFlexibleDeLaBarberiaUsaLaDuracionPersonalizadaDelEmpleado() {
        LocalDate martes = hoy().plusWeeks(6).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));

        TurnoResponse lucas = turnoService.iniciarReserva(
                new ReservaRequest(NEGOCIO_BARBERIA, SRV_CORTE_CLASICO, LUCAS_EMPLEADO, martes, LocalTime.of(10, 0)));
        TurnoResponse diego = turnoService.iniciarReserva(
                new ReservaRequest(NEGOCIO_BARBERIA, SRV_CORTE_CLASICO, DIEGO_ADMIN, martes, LocalTime.of(11, 0)));

        // Lucas 50 min (V2) y Diego 55 min (V3_1) para Corte Clásico + Barba.
        assertThat(horaFin(lucas.id())).isEqualTo(LocalTime.of(10, 50));
        assertThat(horaFin(diego.id())).isEqualTo(LocalTime.of(11, 55));
    }

    @Test
    void liberaVencidosConSistemaExpiracionYElHorarioVuelveAEstarDisponible() {
        OffsetDateTime haceUnMinuto = OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).minusMinutes(1);
        UUID vencido = turno(jdbc).fecha(miercoles).horario(LocalTime.of(9, 0), LocalTime.of(10, 0))
                .estado("PENDIENTE_PAGO").metodoPago(null).bloqueo(haceUnMinuto).insertar();
        // Mientras no corre el scheduler, la disponibilidad ya ignora el bloqueo vencido.
        assertThat(slots()).contains(LocalTime.of(9, 0));

        int liberados = turnoService.liberarBloqueosVencidos();
        entityManager.flush();

        assertThat(liberados).isGreaterThanOrEqualTo(1);
        Map<String, Object> fila = jdbc.queryForMap("select estado, cancelado_por, reembolsado from turnos where id = ?",
                vencido);
        assertThat(fila.get("estado")).isEqualTo(EstadoTurno.CANCELADO.name());
        assertThat(fila.get("cancelado_por")).isEqualTo(CanceladoPor.SISTEMA_EXPIRACION.name());
        assertThat(fila.get("reembolsado")).isEqualTo(false);
        // El slot liberado se puede volver a reservar (el índice parcial ya no lo cuenta).
        TurnoResponse nueva = turnoService.iniciarReserva(
                new ReservaRequest(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL, SOFIA_EMPLEADO, miercoles, LocalTime.of(9, 0)));
        assertThat(nueva.estado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
    }

    @Test
    void pagoConBloqueoExpiradoSeRechazaYNoConfirma() {
        UUID vencido = turno(jdbc).fecha(miercoles).horario(LocalTime.of(9, 0), LocalTime.of(10, 0))
                .estado("PENDIENTE_PAGO").metodoPago(null)
                .bloqueo(OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).minusSeconds(1)).insertar();

        assertThatThrownBy(() -> pagoService.pagarConMercadoPago(
                new PagoMercadoPagoRequest(vencido, ResultadoPagoSimulado.APROBADO)))
                .isInstanceOf(BloqueoExpiradoException.class);
        entityManager.flush();

        assertThat(jdbc.queryForObject("select estado from turnos where id = ?", String.class, vencido))
                .isNotEqualTo("CONFIRMADO");
        assertThat(jdbc.queryForObject("select count(*) from notificaciones_simuladas where turno_id = ?",
                Long.class, vencido)).isZero();
    }

    @Test
    void pagoAprobadoConfirmaCreaElVinculoDeCarteraYElEmail1() {
        // Flor no tiene vínculo con la Barbería en el seed: el primer turno confirmado lo crea.
        autenticarComo(cliente(FLOR_CLIENTE, EMAIL_FLOR));
        LocalDate martes = hoy().plusWeeks(6).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        TurnoResponse reserva = turnoService.iniciarReserva(
                new ReservaRequest(NEGOCIO_BARBERIA, SRV_FADE, LUCAS_EMPLEADO, martes, LocalTime.of(10, 0)));
        assertThat(jdbc.queryForObject("select count(*) from cliente_negocio where cliente_id = ? and negocio_id = ?",
                Long.class, FLOR_CLIENTE, NEGOCIO_BARBERIA)).isZero();

        pagoService.pagarConMercadoPago(new PagoMercadoPagoRequest(reserva.id(), ResultadoPagoSimulado.APROBADO));
        entityManager.flush();

        assertThat(jdbc.queryForObject("select estado from turnos where id = ?", String.class, reserva.id()))
                .isEqualTo("CONFIRMADO");
        assertThat(jdbc.queryForObject("select count(*) from cliente_negocio where cliente_id = ? and negocio_id = ?",
                Long.class, FLOR_CLIENTE, NEGOCIO_BARBERIA)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from notificaciones_simuladas where turno_id = ? "
                + "and tipo_evento = 'CONFIRMACION_TURNO' and destinatario_email = ?", Long.class, reserva.id(),
                EMAIL_FLOR)).isEqualTo(1);
    }

    private LocalTime horaFin(UUID turnoId) {
        return jdbc.queryForObject("select hora_fin from turnos where id = ?", Time.class, turnoId).toLocalTime();
    }

    private java.util.List<LocalTime> slots() {
        return agendaService.calcularDisponibilidad(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL, SOFIA_EMPLEADO, miercoles)
                .slots().stream().map(s -> s.horaInicio()).toList();
    }
}
