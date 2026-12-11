package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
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

/**
 * /api/v1/publico: portal público sin autenticación (no aplica 401/403). Se verifica que
 * responda sin token y también con un token de cualquier rol, y la validación del alta de negocio.
 */
@DisplayName("HTTP /api/v1/publico")
class PublicoControllerIT extends ControllerIntegracionTestBase {

    @Test
    void listadoDeNegociosSinTokenSoloHabilitados() throws Exception {
        ejecutar(get("/api/v1/publico/negocios"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].id", not(hasItem(NEGOCIO_KINESIO.toString()))));
    }

    @Test
    void elPortalPublicoTambienRespondeConTokenDeCualquierRol() throws Exception {
        ejecutar(get("/api/v1/publico/negocios"), tokenAdminBelgrano()).andExpect(status().isOk());
        ejecutar(get("/api/v1/publico/negocios"), tokenClienteJuan()).andExpect(status().isOk());
    }

    @Test
    void unaRutaBajoPublicoQueNoEstaEnLaListaExplicitaExigeAutenticacion() throws Exception {
        // Las rutas GET públicas son explícitas: cualquier otra bajo /publico no queda abierta.
        es401(ejecutar(get("/api/v1/publico/negocios/" + NEGOCIO_BELGRANO + "/turnos"), null));
        es401(ejecutar(get("/api/v1/publico/clientes"), null));
        es401(ejecutar(get("/api/v1/publico/negocios/" + NEGOCIO_BELGRANO + "/servicios/" + SRV_LIMPIEZA_FACIAL
                + "/disponibilidad/extra"), null));
    }

    @Test
    void unaRutaGetPublicaNoHabilitaOtrosMetodosSinToken() throws Exception {
        es401(ejecutarJson(post("/api/v1/publico/negocios"), null, "{}"));
    }

    @Test
    void negocioDeshabilitadoNoSeExponeEnElPortal() throws Exception {
        esProblemDetail(ejecutar(get("/api/v1/publico/negocios/" + NEGOCIO_KINESIO), null), 404,
                "RECURSO_NO_ENCONTRADO");
    }

    @Test
    void serviciosPrestadoresYDisponibilidadSinToken() throws Exception {
        LocalDate miercoles = hoy().plusWeeks(2).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));

        ejecutar(get("/api/v1/publico/negocios/" + NEGOCIO_BELGRANO + "/servicios"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3));
        ejecutar(get("/api/v1/publico/negocios/" + NEGOCIO_BELGRANO + "/servicios/" + SRV_LIMPIEZA_FACIAL
                + "/empleados"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(SOFIA_EMPLEADO.toString()));
        ejecutar(get("/api/v1/publico/negocios/" + NEGOCIO_BELGRANO + "/servicios/" + SRV_LIMPIEZA_FACIAL
                + "/disponibilidad").param("fecha", miercoles.toString()), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[0].horaInicio", startsWith("09:00")))
                .andExpect(jsonPath("$.slots[0].duracionMinutos").value(60));
    }

    @Test
    void registroDeNegocioConConsentimientoResponde201ConTokenDeAdmin() throws Exception {
        ejecutarJson(post("/api/v1/publico/registro-negocio"), null, registroNegocio("true"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuario.rol").value("ADMIN"))
                .andExpect(jsonPath("$.usuario.negocioId").isNotEmpty());
    }

    @Test
    void registroDeNegocioSinConsentimientoResponde400ConProblemDetail() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/publico/registro-negocio"), null, registroNegocio("false")),
                "aceptoLey25326");
    }

    @Test
    void registroDeNegocioConCbuInvalidoResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/publico/registro-negocio"), null,
                registroNegocio("true").replace("\"cbu\":\"0000003100011122233344\"", "\"cbu\":\"123\"")), "cbu");
    }

    private static String registroNegocio(String acepto) {
        return """
                {"nombre":"Spa Integración","rubro":"Spa","direccionLocal":"Calle Falsa 123, CABA",
                 "cbu":"0000003100011122233344","cbuAlias":"SPA.IT",
                 "admin":{"nombreCompleto":"Admin Spa","email":"admin.spa@test.com","password":"Segura123!"},
                 "aceptoLey25326":%s}
                """.formatted(acepto);
    }
}
