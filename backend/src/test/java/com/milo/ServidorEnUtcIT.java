package com.milo;

import static com.milo.support.SeedIds.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.milo.dto.agenda.SlotDisponibleResponse;
import com.milo.dto.turno.ReservaRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.repository.TurnoRepository;
import com.milo.service.AgendaService;
import com.milo.service.TurnoService;
import com.milo.support.IntegracionTestBase;
import java.sql.Time;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.TimeZone;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/**
 * El backend debe comportarse igual sin importar el huso horario de la JVM que lo ejecuta (la
 * aplicación fija explícitamente America/Argentina/Buenos_Aires en {@code ClockConfig}, Jackson
 * y Hibernate). Un contenedor Docker corre por defecto en UTC.
 *
 * <p>Se ejecuta en una corrida PROPIA de failsafe con {@code -Duser.timezone=UTC}
 * (ejecución {@code integracion-servidor-utc} del pom), en otra JVM y con su propio contenedor.
 *
 * <p>Reglas: las horas de agenda y de turnos (columnas TIME) son horas locales del local
 * (docs/02) y la regla de 48 hs (docs/03) se calcula sobre ellas: lo que la aplicación lee y
 * escribe debe coincidir con lo que está en la base.
 */
@Transactional
@DisplayName("Servidor con la JVM en UTC (contenedor Docker por defecto)")
class ServidorEnUtcIT extends IntegracionTestBase {

    @Autowired
    AgendaService agendaService;

    @Autowired
    TurnoService turnoService;

    @Autowired
    TurnoRepository turnoRepository;

    @BeforeAll
    static void precondicionJvmEnUtc() {
        assertThat(TimeZone.getDefault().getID())
                .as("Este test debe correr con -Duser.timezone=UTC (ejecución 'integracion-servidor-utc' de failsafe)")
                .isIn("UTC", "Etc/UTC", "GMT");
    }

    @Test
    void laAgendaDe09a18SeOfreceDesdeLas09() {
        LocalDate miercoles = hoy().plusWeeks(2).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));

        var slots = agendaService.calcularDisponibilidad(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL, SOFIA_EMPLEADO,
                miercoles).slots();

        // Franja de Sofía en V2: 09:00-18:00, Limpieza Facial 60 min + 10 de intervalo.
        assertThat(slots).extracting(SlotDisponibleResponse::horaInicio)
                .startsWith(LocalTime.of(9, 0), LocalTime.of(10, 10))
                .allSatisfy(h -> assertThat(h.plusMinutes(60)).isBeforeOrEqualTo(LocalTime.of(18, 0)));
    }

    @Test
    void elTurnoDelSeedSeLeeConLaHoraQueTieneEnLaBase() {
        LocalTime enLaBase = jdbc.queryForObject("select hora_inicio from turnos where id = ?", Time.class, TRN_101)
                .toLocalTime();

        assertThat(enLaBase).isEqualTo(LocalTime.of(10, 0));
        assertThat(turnoRepository.findById(TRN_101).orElseThrow().getHoraInicio()).isEqualTo(enLaBase);
    }

    @Test
    void laHoraInformadaAlReservarEsLaQueQuedaGuardada() {
        autenticarComo(cliente(JUAN_CLIENTE, EMAIL_JUAN));
        LocalDate miercoles = hoy().plusWeeks(2).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));
        SlotDisponibleResponse primero = agendaService.calcularDisponibilidad(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL,
                SOFIA_EMPLEADO, miercoles).slots().getFirst();

        TurnoResponse reserva = turnoService.iniciarReserva(new ReservaRequest(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL,
                SOFIA_EMPLEADO, miercoles, primero.horaInicio()));

        LocalTime guardada = jdbc.queryForObject("select hora_inicio from turnos where id = ?", Time.class,
                reserva.id()).toLocalTime();
        assertThat(guardada).isEqualTo(reserva.horaInicio());
    }
}
