package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.milo.support.ControllerIntegracionTestBase;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@DisplayName("HTTP /api/v1/pagos")
class PagoSimuladoControllerIT extends ControllerIntegracionTestBase {

    @Autowired
    EntityManager entityManager;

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

    @Nested
    @DisplayName("GET /transferencia/datos/{turnoId}")
    class DatosTransferencia {

        private static final String RUTA = "/api/v1/pagos/transferencia/datos/";

        @Test
        void titularRecibeCbuAliasNombreYMontoDelNegocio() throws Exception {
            String cuerpo = ejecutar(get(RUTA + turnoPendiente), tokenClienteJuan())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.turnoId").value(turnoPendiente))
                    .andExpect(jsonPath("$.codigoReserva").isNotEmpty())
                    .andExpect(jsonPath("$.negocioNombre").value("Estudio Estético Belgrano"))
                    .andExpect(jsonPath("$.cbu").value("0000003100045892104412"))
                    .andExpect(jsonPath("$.cbuAlias").value("ESTETICA.BELGRANO.MP"))
                    .andExpect(jsonPath("$.bloqueoExpiraEn").isNotEmpty())
                    .andReturn().getResponse().getContentAsString();
            assertThat(new BigDecimal(JsonPath.read(cuerpo, "$.montoArs").toString()))
                    .isEqualByComparingTo("28500.00");
            assertThat(jdbc.queryForObject("select estado from turnos where id = ?::uuid", String.class,
                    turnoPendiente)).isEqualTo("PENDIENTE_PAGO");
        }

        @Test
        void sinTokenResponde401YOtrosRoles403() throws Exception {
            es401(ejecutar(get(RUTA + turnoPendiente), null));
            es403(ejecutar(get(RUTA + turnoPendiente), tokenAdminBelgrano()));
            es403(ejecutar(get(RUTA + turnoPendiente), tokenEmpleadoSofia()));
            es403(ejecutar(get(RUTA + turnoPendiente), tokenOwner()));
        }

        @Test
        void turnoDeOtroClienteOInexistenteResponde404() throws Exception {
            esProblemDetail(ejecutar(get(RUTA + turnoPendiente), tokenClienteFlor()), 404, "RECURSO_NO_ENCONTRADO");
            esProblemDetail(ejecutar(get(RUTA + UUID.randomUUID()), tokenClienteJuan()), 404,
                    "RECURSO_NO_ENCONTRADO");
        }

        @Test
        void bloqueoVencidoResponde422BloqueoExpirado() throws Exception {
            actualizarEnBd("update turnos set bloqueo_expira_en = now() - interval '1 minute' where id = ?::uuid",
                    turnoPendiente);

            esProblemDetail(ejecutar(get(RUTA + turnoPendiente), tokenClienteJuan()), 422, "BLOQUEO_EXPIRADO");
        }

        @Test
        void turnoYaPagadoResponde422TurnoNoPendientePago() throws Exception {
            ejecutarJson(post("/api/v1/pagos/mercadopago/simular"), tokenClienteJuan(), pagoMp("APROBADO"))
                    .andExpect(status().isOk());

            esProblemDetail(ejecutar(get(RUTA + turnoPendiente), tokenClienteJuan()), 422,
                    "TURNO_NO_PENDIENTE_PAGO");
        }

        @Test
        void negocioSinCbuNiAliasResponde409TransferenciaNoDisponible() throws Exception {
            actualizarEnBd("update negocios set cbu = null, cbu_alias = null where id = ?", NEGOCIO_BELGRANO);

            esProblemDetail(ejecutar(get(RUTA + turnoPendiente), tokenClienteJuan()), 409,
                    "TRANSFERENCIA_NO_DISPONIBLE");
        }

        @Test
        void negocioConSoloAliasDevuelveCbuNulo() throws Exception {
            actualizarEnBd("update negocios set cbu = null where id = ?", NEGOCIO_BELGRANO);

            ejecutar(get(RUTA + turnoPendiente), tokenClienteJuan())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cbu").doesNotExist())
                    .andExpect(jsonPath("$.cbuAlias").value("ESTETICA.BELGRANO.MP"));
        }

        /** El seed deja al Centro Kinésico sin CBU (V3_1) y sin alias (V2): no podría cobrar por transferencia. */
        @Test
        void enElSeedElCentroKinesicoNoTieneCbuNiAlias() {
            Map<String, Object> fila = jdbc.queryForMap("select cbu, cbu_alias from negocios where id = ?",
                    NEGOCIO_KINESIO);
            assertThat(fila.get("cbu")).isNull();
            assertThat(fila.get("cbu_alias")).isNull();
        }

        /**
         * El test comparte transacción y contexto de persistencia con los requests (MockMvc corre en
         * el mismo hilo): se sincroniza Hibernate antes y después del SQL directo.
         */
        private void actualizarEnBd(String sql, Object... args) {
            entityManager.flush();
            jdbc.update(sql, args);
            entityManager.clear();
        }
    }

    private String pagoMp(String resultado) {
        return "{\"turnoId\":\"" + turnoPendiente + "\",\"resultado\":\"" + resultado + "\"}";
    }

    private String comprobante(String archivo) {
        return "{\"turnoId\":\"" + turnoPendiente + "\",\"nombreArchivo\":\"" + archivo + "\"}";
    }
}
