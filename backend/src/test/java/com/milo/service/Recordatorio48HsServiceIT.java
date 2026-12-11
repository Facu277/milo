package com.milo.service;

import static com.milo.support.SeedIds.*;
import static com.milo.support.TurnoSql.turno;
import static org.assertj.core.api.Assertions.assertThat;

import com.milo.dto.notificacion.RecordatorioSimulacionResponse;
import com.milo.support.IntegracionTestBase;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Pasada real del recordatorio de 48 hs: ventana {@code (now + 48 h, now + 49 h]} evaluada sobre
 * PostgreSQL, exclusión de los turnos que esperan la decisión del cliente y unicidad del email
 * por turno. Sin {@code @Transactional}: cada recordatorio se registra en su propia transacción
 * ({@code REQUIRES_NEW}), así que los datos se confirman y se limpian en {@link #limpiar()}.
 */
@DisplayName("Recordatorio48HsService: ventana real sobre PostgreSQL")
class Recordatorio48HsServiceIT extends IntegracionTestBase {

    @Autowired
    Recordatorio48HsService recordatorioService;

    final List<UUID> creados = new ArrayList<>();

    @AfterEach
    void limpiar() {
        for (UUID id : creados) {
            jdbc.update("delete from notificaciones_simuladas where turno_id = ?", id);
            jdbc.update("delete from turnos where id = ?", id);
        }
    }

    @Test
    void enviaSoloAConfirmadosDentroDeLaVentanaYSinEmergenciaPendienteUnaUnicaVez() {
        // Inicio a ~48 h 30 min: dentro de (now + 48 h, now + 49 h] mientras el test tarde < 30 min.
        LocalDateTime inicio = ahoraLocal().plusHours(48).plusMinutes(30).truncatedTo(ChronoUnit.MINUTES);
        LocalTime fin = finSinCruzarMedianoche(inicio.toLocalTime());
        LocalDateTime fueraDeVentana = ahoraLocal().plusHours(50).truncatedTo(ChronoUnit.MINUTES);

        UUID enVentana = crear(turno(jdbc).fecha(inicio.toLocalDate()).horario(inicio.toLocalTime(), fin)
                .empleado(SOFIA_EMPLEADO).servicio(SRV_LIMPIEZA_FACIAL).cliente(JUAN_CLIENTE).insertar());
        UUID esperandoDecision = crear(turno(jdbc).fecha(inicio.toLocalDate()).horario(inicio.toLocalTime(), fin)
                .empleado(CAMILA_EMPLEADO).servicio(SRV_MANICURIA).cliente(FLOR_CLIENTE)
                .cancelado("EMPLEADO", "Imprevisto del prestador").insertar());
        UUID pendiente = crear(turno(jdbc).fecha(inicio.toLocalDate()).horario(inicio.toLocalTime(), fin)
                .negocio(NEGOCIO_BARBERIA).empleado(LUCAS_EMPLEADO).servicio(SRV_CORTE_CLASICO).cliente(TOMAS_CLIENTE)
                .estado("PENDIENTE_PAGO").metodoPago(null)
                .bloqueo(java.time.OffsetDateTime.now().plusMinutes(15)).insertar());
        UUID lejano = crear(turno(jdbc).fecha(fueraDeVentana.toLocalDate())
                .horario(fueraDeVentana.toLocalTime(), finSinCruzarMedianoche(fueraDeVentana.toLocalTime()))
                .negocio(NEGOCIO_BARBERIA).empleado(DIEGO_ADMIN).servicio(SRV_FADE).cliente(TOMAS_CLIENTE).insertar());

        RecordatorioSimulacionResponse primera = recordatorioService.procesarVentana();

        assertThat(primera.turnosNotificados()).containsExactly(enVentana)
                .doesNotContain(esperandoDecision, pendiente, lejano);
        assertThat(recordatorios(enVentana)).isEqualTo(1);
        assertThat(recordatorios(esperandoDecision) + recordatorios(pendiente) + recordatorios(lejano)).isZero();
        assertThat(jdbc.queryForObject("select destinatario_email from notificaciones_simuladas where turno_id = ?",
                String.class, enVentana)).isEqualTo(EMAIL_JUAN);

        // Segunda pasada (p. ej. otra instancia del scheduler): no duplica.
        RecordatorioSimulacionResponse segunda = recordatorioService.procesarVentana();

        assertThat(segunda.turnosNotificados()).isEmpty();
        assertThat(recordatorios(enVentana)).isEqualTo(1);
    }

    private UUID crear(UUID id) {
        creados.add(id);
        return id;
    }

    private long recordatorios(UUID turnoId) {
        return jdbc.queryForObject("select count(*) from notificaciones_simuladas where turno_id = ? "
                + "and tipo_evento = 'RECORDATORIO_48HS'", Long.class, turnoId);
    }

    private static LocalTime finSinCruzarMedianoche(LocalTime inicio) {
        LocalTime fin = inicio.plusMinutes(30);
        return fin.isAfter(inicio) ? fin : LocalTime.of(23, 59, 59);
    }
}
