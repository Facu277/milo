package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.milo.support.ControllerIntegracionTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("HTTP /api/v1/owner")
class OwnerControllerIT extends ControllerIntegracionTestBase {

    @Test
    void sinTokenResponde401() throws Exception {
        es401(ejecutar(get("/api/v1/owner/negocios"), null));
    }

    @Test
    void conRolesDistintosDeOwnerResponde403() throws Exception {
        es403(ejecutar(get("/api/v1/owner/negocios"), tokenAdminBelgrano()));
        es403(ejecutar(get("/api/v1/owner/metricas"), tokenEmpleadoSofia()));
        es403(ejecutar(get("/api/v1/owner/negocios"), tokenClienteJuan()));
    }

    @Test
    void ownerListaTodosLosNegociosIncluidoElDeshabilitado() throws Exception {
        ejecutar(get("/api/v1/owner/negocios"), tokenOwner())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
        ejecutar(get("/api/v1/owner/metricas"), tokenOwner()).andExpect(status().isOk());
    }

    @Test
    void deshabilitarConMotivoBloqueaDeInmediatoALosUsuariosDelNegocio() throws Exception {
        String tokenLucia = tokenAdminBelgrano();
        ejecutar(get("/api/v1/admin/negocio"), tokenLucia).andExpect(status().isOk());

        ejecutarJson(patch("/api/v1/owner/negocios/" + NEGOCIO_BELGRANO + "/estado"), tokenOwner(),
                "{\"estado\":\"DESHABILITADO\",\"motivo\":\"Auditoría de integración\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("DESHABILITADO"));

        // El JWT emitido antes sigue siendo válido, pero la sesión ya no está vigente.
        esProblemDetail(ejecutar(get("/api/v1/admin/negocio"), tokenLucia), 403, "NEGOCIO_DESHABILITADO");
        ejecutar(get("/api/v1/publico/negocios"), null).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void cambioDeEstadoSinEstadoResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(patch("/api/v1/owner/negocios/" + NEGOCIO_BELGRANO + "/estado"), tokenOwner(),
                "{\"motivo\":\"x\"}"), "estado");
    }

    @Test
    void cambioDeEstadoPorUnAdminResponde403() throws Exception {
        es403(ejecutarJson(patch("/api/v1/owner/negocios/" + NEGOCIO_BELGRANO + "/estado"), tokenAdminBelgrano(),
                "{\"estado\":\"HABILITADO\"}"));
    }
}
