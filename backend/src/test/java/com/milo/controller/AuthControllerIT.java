package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.milo.support.ControllerIntegracionTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * /api/v1/auth con la seguridad real. No hay "rol incorrecto" posible: login y registro son
 * públicos y {@code /me} admite cualquier usuario autenticado; el equivalente al 403 es la cuenta
 * de un negocio DESHABILITADO.
 */
@DisplayName("HTTP /api/v1/auth")
class AuthControllerIT extends ControllerIntegracionTestBase {

    @ParameterizedTest(name = "login {0} -> {2}")
    @CsvSource({
            "owner@milo.app, MiloOwner2026!, OWNER",
            "LUCIA@esteticabelgrano.com.ar, Admin123!, ADMIN",
            "sofia@esteticabelgrano.com.ar, Empleado123!, EMPLEADO",
            "diego@barberianorte.com.ar, Admin123!, ADMIN",
            "juan.perez@gmail.com, Cliente123!, CLIENTE"})
    void loginConCredencialesDelSeedResponde200ConJwt(String email, String password, String rol) throws Exception {
        ejecutarJson(post("/api/v1/auth/login"), null,
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tipoToken").value("Bearer"))
                .andExpect(jsonPath("$.usuario.rol").value(rol));
    }

    @Test
    void loginConContrasenaIncorrectaResponde401() throws Exception {
        esProblemDetail(ejecutarJson(post("/api/v1/auth/login"), null,
                "{\"email\":\"" + EMAIL_JUAN + "\",\"password\":\"incorrecta\"}"), 401, "CREDENCIALES_INVALIDAS");
    }

    @Test
    void loginDeAdminDeNegocioDeshabilitadoResponde403() throws Exception {
        esProblemDetail(ejecutarJson(post("/api/v1/auth/login"), null,
                "{\"email\":\"" + EMAIL_VALERIA + "\",\"password\":\"" + PASSWORD_ADMIN + "\"}"),
                403, "NEGOCIO_DESHABILITADO");
    }

    @Test
    void loginConEmailInvalidoResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/auth/login"), null,
                "{\"email\":\"no-es-email\",\"password\":\"x\"}"), "email");
    }

    @Test
    void meSinTokenResponde401() throws Exception {
        es401(ejecutar(get("/api/v1/auth/me"), null));
    }

    @Test
    void meConTokenAdulteradoResponde401TokenInvalido() throws Exception {
        String token = tokenClienteJuan();
        esProblemDetail(ejecutar(get("/api/v1/auth/me"), token.substring(0, token.length() - 3) + "abc"),
                401, "TOKEN_INVALIDO");
    }

    @Test
    void meConTokenDeAdminDeNegocioDeshabilitadoResponde403() throws Exception {
        esProblemDetail(ejecutar(get("/api/v1/auth/me"), tokenAdminKinesio()), 403, "NEGOCIO_DESHABILITADO");
    }

    @Test
    void meConTokenValidoResponde200ConElPerfil() throws Exception {
        ejecutar(get("/api/v1/auth/me"), tokenEmpleadoSofia())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL_SOFIA))
                .andExpect(jsonPath("$.rol").value("EMPLEADO"))
                .andExpect(jsonPath("$.negocioId").value(NEGOCIO_BELGRANO.toString()));
    }

    @Test
    void registroDeClienteConConsentimientoResponde201() throws Exception {
        ejecutarJson(post("/api/v1/auth/registro-cliente"), null, registro("nuevo.cliente@test.com", "true"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuario.rol").value("CLIENTE"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void registroSinAceptarLaLey25326Responde400ConProblemDetail() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/auth/registro-cliente"), null,
                registro("sin.consentimiento@test.com", "false")), "aceptoLey25326");
    }

    @Test
    void registroSinElCampoDeConsentimientoResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/auth/registro-cliente"), null,
                registro("sin.campo@test.com", null)), "aceptoLey25326");
    }

    @Test
    void registroConEmailExistenteEnOtraCapitalizacionResponde409() throws Exception {
        esProblemDetail(ejecutarJson(post("/api/v1/auth/registro-cliente"), null,
                registro("Juan.Perez@GMAIL.com", "true")), 409, "EMAIL_YA_REGISTRADO");
    }

    private static String registro(String email, String acepto) {
        return "{\"nombreCompleto\":\"Cliente Nuevo\",\"email\":\"" + email + "\",\"telefono\":\"+54 11 5555-0000\","
                + "\"password\":\"Segura123!\"" + (acepto != null ? ",\"aceptoLey25326\":" + acepto : "") + "}";
    }
}
