package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.milo.support.ControllerIntegracionTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("HTTP /api/v1/admin")
class AdminControllerIT extends ControllerIntegracionTestBase {

    @Test
    void sinTokenResponde401() throws Exception {
        es401(ejecutar(get("/api/v1/admin/turnos"), null));
        es401(ejecutar(get("/api/v1/admin/clientes"), null));
    }

    @Test
    void conRolesDistintosDeAdminResponde403() throws Exception {
        es403(ejecutar(get("/api/v1/admin/turnos"), tokenEmpleadoSofia()));
        es403(ejecutar(get("/api/v1/admin/turnos"), tokenClienteJuan()));
        es403(ejecutar(get("/api/v1/admin/turnos"), tokenOwner()));
        es403(ejecutar(get("/api/v1/admin/clientes"), tokenEmpleadoSofia()));
    }

    @Test
    void adminVeLaAgendaYLaCarteraDeSuNegocio() throws Exception {
        ejecutar(get("/api/v1/admin/turnos").param("desde", hoy().minusDays(5).toString())
                .param("hasta", hoy().plusDays(5).toString()), tokenAdminBelgrano())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigoReserva", containsInAnyOrder("TRN-101", "TRN-102", "TRN-103")));
        ejecutar(get("/api/v1/admin/clientes"), tokenAdminBelgrano())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].clienteId", containsInAnyOrder(JUAN_CLIENTE.toString(),
                        FLOR_CLIENTE.toString(), TOMAS_CLIENTE.toString())));
        ejecutar(get("/api/v1/admin/metricas"), tokenAdminBelgrano()).andExpect(status().isOk());
    }

    @Test
    void turnoDeOtroNegocioResponde404() throws Exception {
        esProblemDetail(ejecutar(get("/api/v1/admin/turnos/" + TRN_104), tokenAdminBelgrano()), 404,
                "RECURSO_NO_ENCONTRADO");
        ejecutar(get("/api/v1/admin/turnos/" + TRN_104), tokenAdminBarberia()).andExpect(status().isOk());
    }

    @Test
    void clienteFueraDeLaCarteraResponde404() throws Exception {
        // Flor solo está vinculada con el Estudio Belgrano.
        esProblemDetail(ejecutar(get("/api/v1/admin/clientes/" + FLOR_CLIENTE), tokenAdminBarberia()), 404,
                "RECURSO_NO_ENCONTRADO");
    }

    @Test
    void altaDeServicioResponde201() throws Exception {
        ejecutarJson(post("/api/v1/admin/servicios"), tokenAdminBelgrano(),
                "{\"nombre\":\"Peeling\",\"montoArs\":25000.50,\"duracionMinutos\":40}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Peeling"))
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void altaDeServicioConMontoNegativoResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/admin/servicios"), tokenAdminBelgrano(),
                "{\"nombre\":\"Peeling\",\"montoArs\":-1,\"duracionMinutos\":40}"), "montoArs");
    }

    @Test
    void cancelacionDelAdminSinMotivoResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/admin/turnos/" + TRN_101 + "/cancelar"), tokenAdminBelgrano(),
                "{\"motivo\":\"  \"}"), "motivo");
    }

    @Test
    void notasInternasDeUnClienteDeLaCartera() throws Exception {
        ejecutarJson(patch("/api/v1/admin/clientes/" + JUAN_CLIENTE + "/notas"), tokenAdminBelgrano(),
                "{\"notasInternas\":\"Prefiere turnos por la mañana\"}")
                .andExpect(status().isOk());
    }

    @Test
    void adminDeNegocioDeshabilitadoResponde403() throws Exception {
        esProblemDetail(ejecutar(get("/api/v1/admin/turnos"), tokenAdminKinesio()), 403, "NEGOCIO_DESHABILITADO");
    }
}
