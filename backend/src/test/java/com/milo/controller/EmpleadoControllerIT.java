package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.milo.support.ControllerIntegracionTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("HTTP /api/v1/empleado")
class EmpleadoControllerIT extends ControllerIntegracionTestBase {

    @Test
    void sinTokenResponde401() throws Exception {
        es401(ejecutar(get("/api/v1/empleado/turnos"), null));
    }

    @Test
    void clienteYOwnerReciben403() throws Exception {
        es403(ejecutar(get("/api/v1/empleado/turnos"), tokenClienteJuan()));
        es403(ejecutar(get("/api/v1/empleado/agenda"), tokenOwner()));
    }

    @Test
    void empleadoVeSoloSusTurnos() throws Exception {
        ejecutar(get("/api/v1/empleado/turnos").param("desde", hoy().minusDays(5).toString())
                .param("hasta", hoy().plusDays(5).toString()), tokenEmpleadoSofia())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].codigoReserva").value("TRN-103"))
                .andExpect(jsonPath("$[1].codigoReserva").value("TRN-101"));
    }

    @Test
    void adminQuePrestaServiciosTambienAccedeASuAgenda() throws Exception {
        ejecutar(get("/api/v1/empleado/agenda"), tokenAdminBarberia())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10));
    }

    @Test
    void turnoDeUnCompaneroResponde404() throws Exception {
        esProblemDetail(ejecutar(get("/api/v1/empleado/turnos/" + TRN_101), tokenEmpleadoCamila()), 404,
                "RECURSO_NO_ENCONTRADO");
    }

    @Test
    void cancelacionPorEmergenciaSinMotivoResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/empleado/turnos/" + TRN_101 + "/cancelar-emergencia"),
                tokenEmpleadoSofia(), "{}"), "motivo");
    }

    @Test
    void cancelacionPorEmergenciaConMotivoDisparaElEmail3() throws Exception {
        ejecutarJson(post("/api/v1/empleado/turnos/" + TRN_101 + "/cancelar-emergencia"), tokenEmpleadoSofia(),
                "{\"motivo\":\"Corte de luz en el local\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"))
                .andExpect(jsonPath("$.canceladoPor").value("EMPLEADO"))
                .andExpect(jsonPath("$.esperandoDecisionCliente").value(true));

        assertThat(jdbc.queryForObject("select count(*) from notificaciones_simuladas where turno_id = ? "
                + "and tipo_evento = 'CANCELACION_EMPLEADO' and destinatario_email = ?", Long.class, TRN_101,
                EMAIL_JUAN)).isEqualTo(1);
    }
}
