package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import com.milo.support.ControllerIntegracionTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("HTTP /api/v1/notificaciones-simuladas")
class NotificacionSimuladaControllerIT extends ControllerIntegracionTestBase {

    @BeforeEach
    void bandejaConUnEmailPorNegocio() {
        insertar(NEGOCIO_BELGRANO, TRN_101, EMAIL_JUAN);
        insertar(NEGOCIO_BARBERIA, TRN_104, EMAIL_JUAN);
        insertar(NEGOCIO_BARBERIA, TRN_105, EMAIL_TOMAS);
    }

    @Test
    void sinTokenResponde401() throws Exception {
        es401(ejecutar(get("/api/v1/notificaciones-simuladas"), null));
    }

    @Test
    void empleadoRecibe403() throws Exception {
        es403(ejecutar(get("/api/v1/notificaciones-simuladas"), tokenEmpleadoSofia()));
    }

    @Test
    void clienteVeSoloLosEmailsDirigidosASuDireccion() throws Exception {
        ejecutar(get("/api/v1/notificaciones-simuladas"), tokenClienteJuan())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2));
    }

    @Test
    void adminVeSoloLosEmailsDeSuNegocio() throws Exception {
        ejecutar(get("/api/v1/notificaciones-simuladas"), tokenAdminBarberia())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.contenido[0].negocioId").value(NEGOCIO_BARBERIA.toString()))
                .andExpect(jsonPath("$.contenido[1].negocioId").value(NEGOCIO_BARBERIA.toString()));
    }

    @Test
    void ownerVeTodaLaBandejaSoloComoAuditoriaSinDatosDelCliente() throws Exception {
        ejecutar(get("/api/v1/notificaciones-simuladas"), tokenOwner())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(3))
                .andExpect(jsonPath("$.contenido[*].destinatarioEmail", everyItem(matchesPattern("^.\\*\\*\\*@.+$"))))
                .andExpect(jsonPath("$.contenido[*].cuerpoHtml", everyItem(nullValue())))
                .andExpect(jsonPath("$.contenido[*].acciones", everyItem(empty())));
    }

    private void insertar(UUID negocioId, UUID turnoId, String destinatario) {
        jdbc.update("""
                insert into notificaciones_simuladas (negocio_id, turno_id, destinatario_email, tipo_evento, asunto,
                                                      cuerpo_html)
                values (?, ?, ?, 'CONFIRMACION_TURNO', 'Confirmación', '<p>ok</p>')
                """, negocioId, turnoId, destinatario);
    }
}
