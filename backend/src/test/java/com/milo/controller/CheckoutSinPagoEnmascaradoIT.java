package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static com.milo.support.TurnoSql.turno;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.milo.config.ClockConfig;
import com.milo.support.ControllerIntegracionTestBase;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * El personal del negocio (ADMIN / EMPLEADO) no ve la identidad del cliente en un checkout que
 * todavía no se pagó; el cliente titular sí ve sus datos completos. Juan Ignacio Pérez (seed)
 * inicia un checkout con Sofía en el Estudio Belgrano.
 */
@DisplayName("HTTP: cliente enmascarado en checkouts sin pago para el personal del negocio")
class CheckoutSinPagoEnmascaradoIT extends ControllerIntegracionTestBase {

    private static final String NOMBRE_JUAN = "Juan Ignacio Pérez";

    private LocalDate fecha;
    private UUID pendiente;

    @BeforeEach
    void checkoutDeJuan() {
        fecha = hoy().plusDays(10);
        pendiente = turno(jdbc).cliente(JUAN_CLIENTE).empleado(SOFIA_EMPLEADO).fecha(fecha)
                .horario(LocalTime.of(15, 0), LocalTime.of(16, 0)).estado("PENDIENTE_PAGO").metodoPago(null)
                .bloqueo(OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).plusMinutes(10)).insertar();
    }

    private static void enmascarado(ResultActions r) throws Exception {
        r.andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteNombre").value("J***"))
                .andExpect(jsonPath("$.clienteId").doesNotExist())
                .andExpect(content().string(not(containsString("Ignacio"))))
                .andExpect(content().string(not(containsString(JUAN_CLIENTE.toString()))))
                .andExpect(content().string(not(containsString(EMAIL_JUAN))));
    }

    @Test
    void adminVeElCheckoutEnmascaradoEnElDetalle() throws Exception {
        enmascarado(ejecutar(get("/api/v1/admin/turnos/" + pendiente), tokenAdminBelgrano()));
    }

    @Test
    void adminVeElCheckoutEnmascaradoEnLaAgendaYLosTurnosPagadosConNombre() throws Exception {
        ejecutar(get("/api/v1/admin/turnos").param("fecha", fecha.toString()), tokenAdminBelgrano())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + pendiente + "')].clienteNombre").value("J***"))
                .andExpect(content().string(not(containsString("Ignacio"))));
        // Un turno pagado del mismo cliente (TRN-101) se sigue viendo completo.
        ejecutar(get("/api/v1/admin/turnos/" + TRN_101), tokenAdminBelgrano())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteNombre").value(NOMBRE_JUAN))
                .andExpect(jsonPath("$.clienteId").value(JUAN_CLIENTE.toString()));
    }

    @Test
    void empleadoVeSuCheckoutEnmascaradoEnDetalleYListado() throws Exception {
        enmascarado(ejecutar(get("/api/v1/empleado/turnos/" + pendiente), tokenEmpleadoSofia()));
        ejecutar(get("/api/v1/empleado/turnos").param("desde", fecha.toString()).param("hasta", fecha.toString()),
                tokenEmpleadoSofia())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + pendiente + "')].clienteNombre").value("J***"))
                .andExpect(content().string(not(containsString("Ignacio"))));
    }

    @Test
    void elClienteTitularVeSusDatosCompletosEnSuCheckout() throws Exception {
        ejecutar(get("/api/v1/clientes/me/turnos/" + pendiente), tokenClienteJuan())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_PAGO"))
                .andExpect(jsonPath("$.clienteNombre").value(NOMBRE_JUAN))
                .andExpect(jsonPath("$.clienteId").value(JUAN_CLIENTE.toString()));
    }

    @Test
    void laCancelacionDelAdminDeUnCheckoutSinPagoNoRevelaAlCliente() throws Exception {
        enmascarado(ejecutarJson(post("/api/v1/admin/turnos/" + pendiente + "/cancelar"), tokenAdminBelgrano(),
                "{\"motivo\":\"Horario reservado para mantenimiento\"}")
                .andExpect(jsonPath("$.estado").value("CANCELADO")));
        // Ya cancelado (nunca se pagó), sigue enmascarado en la agenda.
        enmascarado(ejecutar(get("/api/v1/admin/turnos/" + pendiente), tokenAdminBelgrano()));
    }

    @Test
    void alAcreditarseElPagoElNegocioPasaAVerAlCliente() throws Exception {
        // La respuesta del pago es para el titular: datos completos.
        ejecutarJson(post("/api/v1/pagos/mercadopago/simular"), tokenClienteJuan(),
                "{\"turnoId\":\"" + pendiente + "\",\"resultado\":\"APROBADO\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turno.estado").value("CONFIRMADO"))
                .andExpect(jsonPath("$.turno.clienteNombre").value(NOMBRE_JUAN));

        ejecutar(get("/api/v1/admin/turnos/" + pendiente), tokenAdminBelgrano())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteNombre").value(NOMBRE_JUAN))
                .andExpect(jsonPath("$.clienteId").value(JUAN_CLIENTE.toString()));
    }
}
