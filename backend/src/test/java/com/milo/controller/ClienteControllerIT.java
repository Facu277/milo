package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.milo.support.ControllerIntegracionTestBase;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** /api/v1/clientes/me/** (Mis Turnos y derechos ARCO). */
@DisplayName("HTTP /api/v1/clientes/me")
class ClienteControllerIT extends ControllerIntegracionTestBase {

    @Test
    void sinTokenResponde401() throws Exception {
        es401(ejecutar(get("/api/v1/clientes/me/turnos"), null));
        es401(ejecutar(get("/api/v1/clientes/me/privacidad/exportar"), null));
    }

    @Test
    void rolesDeNegocioYOwnerReciben403() throws Exception {
        es403(ejecutar(get("/api/v1/clientes/me/turnos"), tokenAdminBelgrano()));
        es403(ejecutar(get("/api/v1/clientes/me/turnos"), tokenEmpleadoSofia()));
        es403(ejecutar(get("/api/v1/clientes/me/privacidad/exportar"), tokenOwner()));
    }

    @Test
    void misTurnosDelClienteDeTodosLosNegocios() throws Exception {
        ejecutar(get("/api/v1/clientes/me/turnos"), tokenClienteJuan())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].codigoReserva").value("TRN-104"))
                .andExpect(jsonPath("$[1].codigoReserva").value("TRN-101"));
    }

    @Test
    void turnoDeOtroClienteResponde404() throws Exception {
        esProblemDetail(ejecutar(get("/api/v1/clientes/me/turnos/" + TRN_101), tokenClienteFlor()), 404,
                "RECURSO_NO_ENCONTRADO");
    }

    @Test
    void reservaResponde201EnPendientePagoConBloqueo() throws Exception {
        LocalDate miercoles = hoy().plusWeeks(3).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));

        ejecutarJson(post("/api/v1/clientes/me/turnos"), tokenClienteJuan(), reserva(miercoles, "09:00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_PAGO"))
                .andExpect(jsonPath("$.bloqueoExpiraEn").isNotEmpty())
                .andExpect(jsonPath("$.metodoPago").doesNotExist())
                .andExpect(jsonPath("$.codigoReserva", matchesPattern("TRN-[A-Z0-9]{6}")));
        // El mismo slot ya no está disponible.
        esProblemDetail(ejecutarJson(post("/api/v1/clientes/me/turnos"), tokenClienteFlor(),
                reserva(miercoles, "09:00")), 409, "SLOT_NO_DISPONIBLE");
    }

    @Test
    void reservaSinCamposObligatoriosResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/clientes/me/turnos"), tokenClienteJuan(),
                "{\"negocioId\":\"" + NEGOCIO_BELGRANO + "\"}"), "servicioId");
    }

    @Test
    void reservaEnNegocioDeshabilitadoResponde422() throws Exception {
        LocalDate miercoles = hoy().plusWeeks(3).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));
        ejecutarJson(post("/api/v1/clientes/me/turnos"), tokenClienteJuan(),
                "{\"negocioId\":\"" + NEGOCIO_KINESIO + "\",\"servicioId\":\"" + SRV_LIMPIEZA_FACIAL
                        + "\",\"fecha\":\"" + miercoles + "\",\"horaInicio\":\"09:00\"}")
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.codigo").value("NEGOCIO_NO_DISPONIBLE"));
    }

    @Test
    void exportacionArcoResponde200SinPasswordHash() throws Exception {
        ejecutar(get("/api/v1/clientes/me/privacidad/exportar"), tokenClienteJuan())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titular.email").value(EMAIL_JUAN))
                .andExpect(jsonPath("$..passwordHash").isEmpty());
    }

    @Test
    void supresionConConfirmoFalseResponde400ConProblemDetail() throws Exception {
        es400DeValidacion(ejecutarJson(delete("/api/v1/clientes/me/privacidad/suprimir"), tokenClienteTomas(),
                "{\"confirmo\":false}"), "confirmo");
    }

    @Test
    void supresionSinCampoConfirmoResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(delete("/api/v1/clientes/me/privacidad/suprimir"), tokenClienteTomas(), "{}"),
                "confirmo");
    }

    @Test
    void supresionConfirmadaResponde200YElTokenDejaDeSerVigente() throws Exception {
        String token = tokenClienteTomas();

        ejecutarJson(delete("/api/v1/clientes/me/privacidad/suprimir"), token, "{\"confirmo\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turnosConservados").value(2));

        esProblemDetail(ejecutar(get("/api/v1/clientes/me/turnos"), token), 401, "TOKEN_INVALIDO");
    }

    @Test
    void supresionConTurnosFuturosResponde409() throws Exception {
        esProblemDetail(ejecutarJson(delete("/api/v1/clientes/me/privacidad/suprimir"), tokenClienteJuan(),
                "{\"confirmo\":true}"), 409, "SUPRESION_CON_TURNOS_ACTIVOS");
    }

    private static String reserva(LocalDate fecha, String hora) {
        return "{\"negocioId\":\"" + NEGOCIO_BELGRANO + "\",\"servicioId\":\"" + SRV_LIMPIEZA_FACIAL
                + "\",\"empleadoId\":\"" + SOFIA_EMPLEADO + "\",\"fecha\":\"" + fecha + "\",\"horaInicio\":\"" + hora
                + "\"}";
    }
}
