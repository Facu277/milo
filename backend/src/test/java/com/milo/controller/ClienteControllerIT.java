package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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

    private static final String PASSWORD_JSON = "\"passwordActual\":\"" + PASSWORD_CLIENTE + "\"";
    private static final String SUPRESION_CONFIRMADA = "{\"confirmo\":true," + PASSWORD_JSON + "}";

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
    void conTresCheckoutsAbiertosElCuartoResponde409LimiteReservasPendientesYOtroClientePuedeReservar()
            throws Exception {
        LocalDate miercoles = hoy().plusWeeks(3).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));
        // Agenda de Sofía: 09:00-18:00 con 10 min entre turnos de 60 min (slots 09:00, 10:10, 11:20, 12:30...).
        for (String hora : new String[] {"09:00", "10:10", "11:20"}) {
            ejecutarJson(post("/api/v1/clientes/me/turnos"), tokenClienteJuan(), reserva(miercoles, hora))
                    .andExpect(status().isCreated());
        }

        esProblemDetail(ejecutarJson(post("/api/v1/clientes/me/turnos"), tokenClienteJuan(),
                reserva(miercoles, "12:30")), 409, "LIMITE_RESERVAS_PENDIENTES");
        assertThat(jdbc.queryForObject("select count(*) from turnos where cliente_id = ? and fecha = ?",
                Long.class, JUAN_CLIENTE, miercoles)).isEqualTo(3L);
        // El límite es por cliente: el mismo horario sigue libre para otra persona.
        ejecutarJson(post("/api/v1/clientes/me/turnos"), tokenClienteFlor(), reserva(miercoles, "12:30"))
                .andExpect(status().isCreated());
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
    void exportacionArcoIncluyeLasNotasInternasDeCadaNegocioSoloDelTitular() throws Exception {
        jdbc.update("update cliente_negocio set notas_internas = ? where cliente_id = ? and negocio_id = ?",
                "Belgrano: prefiere turnos por la manana", JUAN_CLIENTE, NEGOCIO_BELGRANO);
        jdbc.update("update cliente_negocio set notas_internas = ? where cliente_id = ?",
                "Nota privada sobre Flor", FLOR_CLIENTE);

        ejecutar(get("/api/v1/clientes/me/privacidad/exportar"), tokenClienteJuan())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.negociosVinculados.length()").value(2))
                .andExpect(jsonPath("$.negociosVinculados[?(@.negocioId == '" + NEGOCIO_BELGRANO + "')].notasInternas")
                        .value("Belgrano: prefiere turnos por la manana"))
                // Sin notas: la clave está presente con null (estructura estable).
                .andExpect(jsonPath("$.negociosVinculados[?(@.negocioId == '" + NEGOCIO_BARBERIA + "')]"
                        + ".notasInternas").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.nullValue())))
                .andExpect(content().string(not(containsString("Nota privada sobre Flor"))));

        ejecutar(get("/api/v1/clientes/me/privacidad/exportar"), tokenClienteFlor())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.negociosVinculados.length()").value(1))
                .andExpect(jsonPath("$.negociosVinculados[0].notasInternas").value("Nota privada sobre Flor"))
                .andExpect(content().string(not(containsString("prefiere turnos por la manana"))));
    }

    @Test
    void supresionConConfirmoFalseResponde400ConProblemDetail() throws Exception {
        es400DeValidacion(ejecutarJson(delete("/api/v1/clientes/me/privacidad/suprimir"), tokenClienteTomas(),
                "{\"confirmo\":false," + PASSWORD_JSON + "}"), "confirmo");
    }

    @Test
    void supresionSinCampoConfirmoResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(delete("/api/v1/clientes/me/privacidad/suprimir"), tokenClienteTomas(), "{}"),
                "confirmo");
    }

    @Test
    void supresionConfirmadaResponde200YElTokenDejaDeSerVigente() throws Exception {
        String token = tokenClienteTomas();

        ejecutarJson(delete("/api/v1/clientes/me/privacidad/suprimir"), token, SUPRESION_CONFIRMADA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turnosConservados").value(2));

        esProblemDetail(ejecutar(get("/api/v1/clientes/me/turnos"), token), 401, "TOKEN_INVALIDO");
    }

    @Test
    void supresionConTurnosFuturosResponde409() throws Exception {
        esProblemDetail(ejecutarJson(delete("/api/v1/clientes/me/privacidad/suprimir"), tokenClienteJuan(),
                SUPRESION_CONFIRMADA), 409, "SUPRESION_CON_TURNOS_ACTIVOS");
    }

    // ---- reautenticación con la contraseña actual (N3) ----

    @Test
    void supresionSinPasswordActualResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(delete("/api/v1/clientes/me/privacidad/suprimir"), tokenClienteTomas(),
                "{\"confirmo\":true}"), "passwordActual");
        assertThat(jdbc.queryForObject("select anonimizado from clientes where id = ?", Boolean.class,
                TOMAS_CLIENTE)).isFalse();
    }

    @Test
    void supresionConPasswordIncorrectaResponde403YNoAnonimizaNiCierraLaSesion() throws Exception {
        String token = tokenClienteTomas();

        esProblemDetail(ejecutarJson(delete("/api/v1/clientes/me/privacidad/suprimir"), token,
                "{\"confirmo\":true,\"passwordActual\":\"NoEsLaMia1!\"}"), 403, "PASSWORD_ACTUAL_INCORRECTA");

        assertThat(jdbc.queryForObject("select anonimizado from clientes where id = ?", Boolean.class,
                TOMAS_CLIENTE)).isFalse();
        // 403 y no 401: el token sigue vigente (el frontend no debe cerrar la sesión).
        ejecutar(get("/api/v1/clientes/me/turnos"), token).andExpect(status().isOk());
    }

    @Test
    void cambioDeEmailSinPasswordActualResponde400() throws Exception {
        esProblemDetail(ejecutarJson(patch("/api/v1/clientes/me/privacidad/rectificar"), tokenClienteJuan(),
                "{\"email\":\"juan.nuevo@correo.test\"}"), 400, "PASSWORD_ACTUAL_REQUERIDA");
        assertThat(jdbc.queryForObject("select email from clientes where id = ?", String.class, JUAN_CLIENTE))
                .isEqualTo(EMAIL_JUAN);
    }

    @Test
    void cambioDeEmailAjenoConPasswordIncorrectaResponde403SinRevelarQueElEmailExiste() throws Exception {
        esProblemDetail(ejecutarJson(patch("/api/v1/clientes/me/privacidad/rectificar"), tokenClienteJuan(),
                "{\"email\":\"" + EMAIL_FLOR + "\",\"passwordActual\":\"NoEsLaMia1!\"}"), 403,
                "PASSWORD_ACTUAL_INCORRECTA");
    }

    @Test
    void cambioDeEmailAjenoConPasswordCorrectaResponde409() throws Exception {
        esProblemDetail(ejecutarJson(patch("/api/v1/clientes/me/privacidad/rectificar"), tokenClienteJuan(),
                "{\"email\":\"" + EMAIL_FLOR + "\"," + PASSWORD_JSON + "}"), 409, "EMAIL_YA_REGISTRADO");
    }

    @Test
    void cambioDeEmailConPasswordCorrectaResponde200ConTokenNuevo() throws Exception {
        String tokenViejo = tokenClienteJuan();

        ejecutarJson(patch("/api/v1/clientes/me/privacidad/rectificar"), tokenViejo,
                "{\"email\":\"Juan.Nuevo@Correo.test\"," + PASSWORD_JSON + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailModificado").value(true))
                .andExpect(jsonPath("$.datos.email").value("juan.nuevo@correo.test"))
                .andExpect(jsonPath("$.nuevaSesion.token").isNotEmpty())
                .andExpect(content().string(not(containsString(PASSWORD_CLIENTE))));

        esProblemDetail(ejecutar(get("/api/v1/clientes/me/turnos"), tokenViejo), 401, "TOKEN_INVALIDO");
    }

    @Test
    void rectificacionDelDniResponde200YQuedaPersistido() throws Exception {
        ejecutarJson(patch("/api/v1/clientes/me/privacidad/rectificar"), tokenClienteJuan(), "{\"dni\":\"40111222\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.camposModificados.length()").value(1))
                .andExpect(jsonPath("$.camposModificados[0]").value("dni"))
                .andExpect(jsonPath("$.datos.dni").value("40111222"))
                .andExpect(jsonPath("$.emailModificado").value(false));

        assertThat(jdbc.queryForObject("select dni from clientes where id = ?",
                String.class, JUAN_CLIENTE)).isEqualTo("40111222");
    }

    @Test
    void rectificacionConDniVacioQuitaElDniOpcional() throws Exception {
        ejecutarJson(patch("/api/v1/clientes/me/privacidad/rectificar"), tokenClienteJuan(), "{\"dni\":\"\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.camposModificados[0]").value("dni"))
                .andExpect(jsonPath("$.datos.dni").doesNotExist());

        assertThat(jdbc.queryForObject("select dni from clientes where id = ?",
                String.class, JUAN_CLIENTE)).isNull();
    }

    @Test
    void rectificacionConDniInvalidoResponde400ConLaMismaReglaQueElRegistro() throws Exception {
        for (String invalido : new String[] {"30.111.222", "123456", "123456789", "3011122A"}) {
            es400DeValidacion(ejecutarJson(patch("/api/v1/clientes/me/privacidad/rectificar"), tokenClienteJuan(),
                    "{\"dni\":\"" + invalido + "\"}"), "dni");
        }
        assertThat(jdbc.queryForObject("select dni from clientes where id = ?",
                String.class, JUAN_CLIENTE)).isEqualTo("30111222");
    }

    @Test
    void rectificacionConUnDniYaUsadoPorOtroClienteSeAceptaPorqueNoHayRestriccionDeUnicidad() throws Exception {
        // V1..V4 no definen UNIQUE sobre clientes.dni: Tomás tiene 35444555.
        ejecutarJson(patch("/api/v1/clientes/me/privacidad/rectificar"), tokenClienteJuan(), "{\"dni\":\"35444555\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datos.dni").value("35444555"));
    }

    @Test
    void rectificacionConValoresIdenticosALosActualesResponde200SinCambios() throws Exception {
        ejecutarJson(patch("/api/v1/clientes/me/privacidad/rectificar"), tokenClienteJuan(),
                "{\"nombreCompleto\":\"Juan Ignacio Pérez\",\"telefono\":\"+54 9 11 6000-0001\","
                        + "\"email\":\"" + EMAIL_JUAN + "\",\"dni\":\"30111222\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.camposModificados.length()").value(0))
                .andExpect(jsonPath("$.emailModificado").value(false))
                .andExpect(jsonPath("$.nuevaSesion").doesNotExist());
    }

    private static String reserva(LocalDate fecha, String hora) {
        return "{\"negocioId\":\"" + NEGOCIO_BELGRANO + "\",\"servicioId\":\"" + SRV_LIMPIEZA_FACIAL
                + "\",\"empleadoId\":\"" + SOFIA_EMPLEADO + "\",\"fecha\":\"" + fecha + "\",\"horaInicio\":\"" + hora
                + "\"}";
    }
}
