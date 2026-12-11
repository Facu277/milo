package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.milo.support.ControllerIntegracionTestBase;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("HTTP /api/v1/pagos")
class PagoSimuladoControllerIT extends ControllerIntegracionTestBase {

    String turnoPendiente;

    @BeforeEach
    void reservarComoJuan() throws Exception {
        LocalDate miercoles = hoy().plusWeeks(4).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));
        String cuerpo = ejecutarJson(post("/api/v1/clientes/me/turnos"), tokenClienteJuan(),
                "{\"negocioId\":\"" + NEGOCIO_BELGRANO + "\",\"servicioId\":\"" + SRV_LIMPIEZA_FACIAL
                        + "\",\"empleadoId\":\"" + SOFIA_EMPLEADO + "\",\"fecha\":\"" + miercoles
                        + "\",\"horaInicio\":\"09:00\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        turnoPendiente = JsonPath.read(cuerpo, "$.id");
    }

    @Test
    void sinTokenResponde401() throws Exception {
        es401(ejecutarJson(post("/api/v1/pagos/mercadopago/simular"), null, pagoMp("APROBADO")));
    }

    @Test
    void rolesDistintosDeClienteReciben403() throws Exception {
        es403(ejecutarJson(post("/api/v1/pagos/mercadopago/simular"), tokenAdminBelgrano(), pagoMp("APROBADO")));
        es403(ejecutarJson(post("/api/v1/pagos/mercadopago/simular"), tokenOwner(), pagoMp("APROBADO")));
        es403(ejecutarJson(post("/api/v1/pagos/transferencia/comprobante"), tokenEmpleadoSofia(),
                comprobante("comprobante.pdf")));
    }

    @Test
    void pagoMercadoPagoAprobadoConfirmaElTurnoYGeneraElEmail1() throws Exception {
        ejecutarJson(post("/api/v1/pagos/mercadopago/simular"), tokenClienteJuan(), pagoMp("APROBADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("APROBADO"))
                .andExpect(jsonPath("$.turno.estado").value("CONFIRMADO"))
                .andExpect(jsonPath("$.turno.metodoPago").value("MERCADO_PAGO"));

        assertThat(jdbc.queryForObject("select count(*) from notificaciones_simuladas where turno_id = ?::uuid "
                + "and tipo_evento = 'CONFIRMACION_TURNO'", Long.class, turnoPendiente)).isEqualTo(1);
    }

    @Test
    void pagoRechazadoNoConfirma() throws Exception {
        ejecutarJson(post("/api/v1/pagos/mercadopago/simular"), tokenClienteJuan(), pagoMp("RECHAZADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("RECHAZADO"))
                .andExpect(jsonPath("$.turno.estado").value("PENDIENTE_PAGO"));
    }

    @Test
    void comprobanteDeTransferenciaConfirma() throws Exception {
        ejecutarJson(post("/api/v1/pagos/transferencia/comprobante"), tokenClienteJuan(),
                comprobante("transferencia.pdf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turno.estado").value("CONFIRMADO"))
                .andExpect(jsonPath("$.turno.metodoPago").value("TRANSFERENCIA"));
    }

    @Test
    void pagoDelTurnoDeOtroClienteResponde404() throws Exception {
        esProblemDetail(ejecutarJson(post("/api/v1/pagos/mercadopago/simular"), tokenClienteFlor(),
                pagoMp("APROBADO")), 404, "RECURSO_NO_ENCONTRADO");
    }

    @Test
    void pagoSinResultadoResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/pagos/mercadopago/simular"), tokenClienteJuan(),
                "{\"turnoId\":\"" + turnoPendiente + "\"}"), "resultado");
    }

    @Test
    void comprobanteConExtensionNoPermitidaResponde400() throws Exception {
        es400DeValidacion(ejecutarJson(post("/api/v1/pagos/transferencia/comprobante"), tokenClienteJuan(),
                comprobante("comprobante.exe")), "nombreArchivo");
    }

    private String pagoMp(String resultado) {
        return "{\"turnoId\":\"" + turnoPendiente + "\",\"resultado\":\"" + resultado + "\"}";
    }

    private String comprobante(String archivo) {
        return "{\"turnoId\":\"" + turnoPendiente + "\",\"nombreArchivo\":\"" + archivo + "\"}";
    }
}
