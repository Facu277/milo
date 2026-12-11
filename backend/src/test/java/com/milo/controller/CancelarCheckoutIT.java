package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.milo.support.ControllerIntegracionTestBase;
import jakarta.persistence.EntityManager;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * "Cancelar reserva" desde el checkout: el cliente abandona un {@code PENDIENTE_PAGO} antes de
 * pagar y el horario se libera al instante, sin esperar los 10 min del bloqueo ni al scheduler.
 */
@DisplayName("HTTP: el cliente cancela su checkout antes de pagar")
class CancelarCheckoutIT extends ControllerIntegracionTestBase {

    private static final String RESERVAS = "/api/v1/clientes/me/turnos";

    @Autowired
    EntityManager entityManager;

    LocalDate miercoles;

    @BeforeEach
    void preparar() {
        miercoles = hoy().plusWeeks(5).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));
    }

    @Test
    void cancelarSinCuerpoLiberaElHorarioYOtroClienteLoReservaAlInstante() throws Exception {
        UUID checkout = reservar(tokenClienteJuan());
        ejecutar(get(disponibilidad()), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[*].horaInicio", not(hasItem(startsWith("09:00")))));

        ejecutar(post(RESERVAS + "/" + checkout + "/cancelar"), tokenClienteJuan())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADO"))
                .andExpect(jsonPath("$.canceladoPor").value("CLIENTE"));

        Map<String, Object> fila = fila(checkout);
        assertThat(fila.get("estado")).isEqualTo("CANCELADO");
        assertThat(fila.get("cancelado_por")).isEqualTo("CLIENTE");
        assertThat(fila.get("motivo_cancelacion")).isEqualTo("Checkout abandonado por el cliente antes de pagar.");
        assertThat(fila.get("reembolsado")).isEqualTo(false);
        // El horario vuelve a estar disponible y otro cliente lo toma sin 409.
        ejecutar(get(disponibilidad()), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[*].horaInicio", hasItem(startsWith("09:00"))));
        UUID nuevo = reservar(tokenClienteFlor());
        assertThat(nuevo).isNotEqualTo(checkout);
        // Cancelar un checkout sin pagar no envía emails.
        assertThat(jdbc.queryForObject("select count(*) from notificaciones_simuladas where turno_id = ?",
                Long.class, checkout)).isZero();
    }

    @Test
    void otroClienteNoPuedeCancelarElCheckoutAjeno() throws Exception {
        UUID checkout = reservar(tokenClienteJuan());

        esProblemDetail(ejecutar(post(RESERVAS + "/" + checkout + "/cancelar"), tokenClienteFlor()), 404,
                "RECURSO_NO_ENCONTRADO");

        assertThat(fila(checkout).get("estado")).isEqualTo("PENDIENTE_PAGO");
    }

    @Test
    void elCheckoutCanceladoYaNoSePuedePagar() throws Exception {
        UUID checkout = reservar(tokenClienteJuan());
        ejecutar(post(RESERVAS + "/" + checkout + "/cancelar"), tokenClienteJuan()).andExpect(status().isOk());

        esProblemDetail(ejecutarJson(post("/api/v1/pagos/mercadopago/simular"), tokenClienteJuan(),
                "{\"turnoId\":\"" + checkout + "\",\"resultado\":\"APROBADO\"}"), 422, "TURNO_NO_PENDIENTE_PAGO");

        assertThat(fila(checkout).get("estado")).isEqualTo("CANCELADO");
    }

    private UUID reservar(String token) throws Exception {
        String json = ejecutarJson(post(RESERVAS), token, reserva())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_PAGO"))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private Map<String, Object> fila(UUID turnoId) {
        entityManager.flush();
        return jdbc.queryForMap("select estado, cancelado_por, motivo_cancelacion, reembolsado from turnos where id = ?",
                turnoId);
    }

    private String disponibilidad() {
        return "/api/v1/publico/negocios/" + NEGOCIO_BELGRANO + "/servicios/" + SRV_LIMPIEZA_FACIAL
                + "/disponibilidad?empleadoId=" + SOFIA_EMPLEADO + "&fecha=" + miercoles;
    }

    private String reserva() {
        return "{\"negocioId\":\"" + NEGOCIO_BELGRANO + "\",\"servicioId\":\"" + SRV_LIMPIEZA_FACIAL
                + "\",\"empleadoId\":\"" + SOFIA_EMPLEADO + "\",\"fecha\":\"" + miercoles
                + "\",\"horaInicio\":\"09:00\"}";
    }
}
