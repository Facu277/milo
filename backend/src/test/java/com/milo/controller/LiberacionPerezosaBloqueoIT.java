package com.milo.controller;

import static com.milo.support.SeedIds.*;
import static com.milo.support.TurnoSql.turno;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.milo.config.ClockConfig;
import com.milo.scheduler.LiberacionBloqueosScheduler;
import com.milo.service.TurnoService;
import com.milo.support.ControllerIntegracionTestBase;
import jakarta.persistence.EntityManager;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/**
 * Regresión del 409 espurio tras el vencimiento del bloqueo de 10 min (docs/02 §2.4): la
 * disponibilidad ya mostraba el slot libre, pero {@code uk_turnos_slot_activo} /
 * {@code ex_turnos_sin_solapamiento} seguían contando el {@code PENDIENTE_PAGO} vencido hasta la
 * próxima pasada de {@link LiberacionBloqueosScheduler} (cada 60 s). En la suite los schedulers
 * están desactivados ({@code milo.scheduling.enabled=false}): todo lo que se libera acá lo libera
 * la propia reserva.
 */
@DisplayName("HTTP: reservar un slot cuyo checkout venció sin esperar al scheduler")
class LiberacionPerezosaBloqueoIT extends ControllerIntegracionTestBase {

    private static final String RESERVAS = "/api/v1/clientes/me/turnos";

    @Autowired
    EntityManager entityManager;

    @Autowired
    ApplicationContext context;

    LocalDate miercoles;

    @BeforeEach
    void preparar() {
        miercoles = hoy().plusWeeks(5).with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));
    }

    @Test
    void elSchedulerNoCorreEnLaSuite() {
        assertThat(context.getBeansOfType(LiberacionBloqueosScheduler.class)).isEmpty();
    }

    @Test
    void checkoutVencidoDelMismoSlotOtroClienteReserva201SinQueCorraElScheduler() throws Exception {
        UUID original = reservar(tokenClienteJuan(), "09:00");
        vencerBloqueo(original);
        // Precondición del bug: la disponibilidad pública ya muestra el horario libre.
        ejecutar(get(disponibilidad()), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[*].horaInicio", hasItem(startsWith("09:00"))));

        UUID nuevo = reservar(tokenClienteFlor(), "09:00");

        assertThat(nuevo).isNotEqualTo(original);
        Map<String, Object> vencido = fila(original);
        assertThat(vencido.get("estado")).isEqualTo("CANCELADO");
        assertThat(vencido.get("cancelado_por")).isEqualTo("SISTEMA_EXPIRACION");
        assertThat(vencido.get("motivo_cancelacion")).isEqualTo(TurnoService.MOTIVO_EXPIRACION);
        assertThat(vencido.get("reembolsado")).isEqualTo(false);
        assertThat(vencido.get("metodo_pago")).isNull();
        Map<String, Object> ganador = fila(nuevo);
        assertThat(ganador.get("estado")).isEqualTo("PENDIENTE_PAGO");
        assertThat(ganador.get("cliente_id")).isEqualTo(FLOR_CLIENTE);
        assertThat(activosDeSofia()).isEqualTo(1L);
        // Igual que el scheduler: la expiración no genera emails.
        assertThat(jdbc.queryForObject("select count(*) from notificaciones_simuladas where turno_id = ?",
                Long.class, original)).isZero();
    }

    @Test
    void checkoutVencidoConSolapeParcialTambienSeLibera() throws Exception {
        // 09:30-10:30 no comparte hora de inicio con el slot 09:00-10:00: solo la exclusion
        // constraint lo veía, y también producía el 409 espurio.
        UUID vencido = turno(jdbc).cliente(TOMAS_CLIENTE).fecha(miercoles)
                .horario(LocalTime.of(9, 30), LocalTime.of(10, 30)).estado("PENDIENTE_PAGO").metodoPago(null)
                .bloqueo(OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).minusMinutes(2)).insertar();

        reservar(tokenClienteJuan(), "09:00");

        assertThat(fila(vencido).get("estado")).isEqualTo("CANCELADO");
        assertThat(fila(vencido).get("cancelado_por")).isEqualTo("SISTEMA_EXPIRACION");
        assertThat(activosDeSofia()).isEqualTo(1L);
    }

    @Test
    void checkoutVigenteSigueRespondiendo409YNoSeToca() throws Exception {
        UUID original = reservar(tokenClienteJuan(), "09:00");

        esProblemDetail(ejecutarJson(post(RESERVAS), tokenClienteFlor(), reserva("09:00")), 409,
                "SLOT_NO_DISPONIBLE");

        Map<String, Object> fila = fila(original);
        assertThat(fila.get("estado")).isEqualTo("PENDIENTE_PAGO");
        assertThat(fila.get("cancelado_por")).isNull();
    }

    @Test
    void checkoutVencidoDeOtroPrestadorEnElMismoHorarioNoSeToca() throws Exception {
        UUID deCamila = turno(jdbc).empleado(CAMILA_EMPLEADO).cliente(TOMAS_CLIENTE).fecha(miercoles)
                .horario(LocalTime.of(9, 0), LocalTime.of(10, 0)).estado("PENDIENTE_PAGO").metodoPago(null)
                .bloqueo(OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).minusMinutes(2)).insertar();

        reservar(tokenClienteJuan(), "09:00");

        Map<String, Object> fila = fila(deCamila);
        assertThat(fila.get("estado")).isEqualTo("PENDIENTE_PAGO");
        assertThat(fila.get("cancelado_por")).isNull();
    }

    @Test
    void otrosEstadosActivosDelSlotNoSeLiberan() throws Exception {
        // Un CONFIRMADO con bloqueo_expira_en en el pasado (dato histórico del checkout) sigue ocupando.
        UUID confirmado = turno(jdbc).cliente(TOMAS_CLIENTE).fecha(miercoles)
                .horario(LocalTime.of(9, 0), LocalTime.of(10, 0)).estado("CONFIRMADO")
                .bloqueo(OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).minusMinutes(30)).insertar();

        esProblemDetail(ejecutarJson(post(RESERVAS), tokenClienteJuan(), reserva("09:00")), 409,
                "SLOT_NO_DISPONIBLE");

        assertThat(fila(confirmado).get("estado")).isEqualTo("CONFIRMADO");
    }

    // ------------------------------------------------------------------
    // Los otros caminos que ocupan un horario nuevo
    // ------------------------------------------------------------------

    @Test
    void altaManualDelAdminSobreUnCheckoutVencidoResponde201() throws Exception {
        UUID vencido = checkoutVencidoDeTomasConSofia(LocalTime.of(9, 0), LocalTime.of(10, 0));

        String json = ejecutarJson(post("/api/v1/admin/turnos"), tokenAdminBelgrano(),
                "{\"clienteId\":\"" + JUAN_CLIENTE + "\",\"servicioId\":\"" + SRV_LIMPIEZA_FACIAL
                        + "\",\"empleadoId\":\"" + SOFIA_EMPLEADO + "\",\"fecha\":\"" + miercoles
                        + "\",\"horaInicio\":\"09:00\",\"metodoPago\":\"MERCADO_PAGO\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"))
                .andReturn().getResponse().getContentAsString();

        assertExpiradoPorSistema(vencido);
        UUID nuevo = UUID.fromString(JsonPath.read(json, "$.id"));
        assertThat(fila(nuevo).get("cliente_id")).isEqualTo(JUAN_CLIENTE);
        assertThat(activosDeSofia()).isEqualTo(1L);
        // Solo el turno nuevo genera el Email 1; la expiración no notifica.
        assertThat(emailsDe(vencido)).isZero();
        assertThat(emailsDe(nuevo)).isEqualTo(1L);
    }

    @Test
    void reasignacionDelAdminAUnPrestadorConUnCheckoutVencidoEnEseHorarioResponde200() throws Exception {
        UUID deCamila = turno(jdbc).empleado(CAMILA_EMPLEADO).cliente(JUAN_CLIENTE).fecha(miercoles)
                .horario(LocalTime.of(9, 0), LocalTime.of(10, 0)).estado("CONFIRMADO").insertar();
        UUID vencido = checkoutVencidoDeTomasConSofia(LocalTime.of(9, 0), LocalTime.of(10, 0));

        ejecutarJson(patch("/api/v1/admin/turnos/" + deCamila + "/empleado"), tokenAdminBelgrano(),
                "{\"empleadoId\":\"" + SOFIA_EMPLEADO + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.empleadoId").value(SOFIA_EMPLEADO.toString()));

        assertExpiradoPorSistema(vencido);
        assertThat(jdbc.queryForObject("select empleado_id from turnos where id = ?", UUID.class, deCamila))
                .isEqualTo(SOFIA_EMPLEADO);
        assertThat(fila(deCamila).get("estado")).isEqualTo("CONFIRMADO");
        assertThat(activosDeSofia()).isEqualTo(1L);
    }

    @Test
    void reprogramacionDelClienteAUnHorarioConUnCheckoutVencidoResponde201() throws Exception {
        UUID original = turno(jdbc).cliente(JUAN_CLIENTE).fecha(miercoles)
                .horario(LocalTime.of(14, 0), LocalTime.of(15, 0)).estado("CONFIRMADO").insertar();
        UUID vencido = checkoutVencidoDeTomasConSofia(LocalTime.of(9, 0), LocalTime.of(10, 0));

        String json = ejecutarJson(post(RESERVAS + "/" + original + "/reprogramar"), tokenClienteJuan(),
                "{\"fecha\":\"" + miercoles + "\",\"horaInicio\":\"09:00\",\"empleadoId\":\"" + SOFIA_EMPLEADO
                        + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"))
                .andReturn().getResponse().getContentAsString();

        assertExpiradoPorSistema(vencido);
        assertThat(fila(original).get("estado")).isEqualTo("REPROGRAMADO");
        UUID nuevo = UUID.fromString(JsonPath.read(json, "$.id"));
        assertThat(fila(nuevo).get("metodo_pago")).isEqualTo("MERCADO_PAGO");
        assertThat(activosDeSofia()).isEqualTo(1L);
        assertThat(emailsDe(vencido)).isZero();
    }

    @Test
    void reprogramacionAUnHorarioConCheckoutVigenteSigueRespondiendo409() throws Exception {
        UUID original = turno(jdbc).cliente(JUAN_CLIENTE).fecha(miercoles)
                .horario(LocalTime.of(14, 0), LocalTime.of(15, 0)).estado("CONFIRMADO").insertar();
        UUID vigente = turno(jdbc).cliente(TOMAS_CLIENTE).fecha(miercoles)
                .horario(LocalTime.of(9, 0), LocalTime.of(10, 0)).estado("PENDIENTE_PAGO").metodoPago(null)
                .bloqueo(OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).plusMinutes(10)).insertar();

        esProblemDetail(ejecutarJson(post(RESERVAS + "/" + original + "/reprogramar"), tokenClienteJuan(),
                "{\"fecha\":\"" + miercoles + "\",\"horaInicio\":\"09:00\",\"empleadoId\":\"" + SOFIA_EMPLEADO
                        + "\"}"), 409, "SLOT_NO_DISPONIBLE");

        assertThat(fila(vigente).get("estado")).isEqualTo("PENDIENTE_PAGO");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private UUID reservar(String token, String hora) throws Exception {
        String json = ejecutarJson(post(RESERVAS), token, reserva(hora))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_PAGO"))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    /**
     * Simula el paso del tiempo: el bloqueo venció hace un minuto. Antes se vuelca y vacía el
     * contexto de persistencia de la transacción del test (lo comparten los requests de MockMvc),
     * para que la siguiente reserva lea la fila desde PostgreSQL y no la copia en memoria.
     */
    private void vencerBloqueo(UUID turnoId) {
        entityManager.flush();
        entityManager.clear();
        OffsetDateTime haceUnMinuto = OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).minusMinutes(1);
        assertThat(jdbc.update("update turnos set bloqueo_expira_en = ? where id = ?",
                Timestamp.from(haceUnMinuto.toInstant()), turnoId)).isEqualTo(1);
    }

    /** Checkout de Tomás con Sofía en {@link #miercoles}, con el bloqueo vencido hace 2 minutos. */
    private UUID checkoutVencidoDeTomasConSofia(LocalTime inicio, LocalTime fin) {
        return turno(jdbc).cliente(TOMAS_CLIENTE).fecha(miercoles).horario(inicio, fin).estado("PENDIENTE_PAGO")
                .metodoPago(null).bloqueo(OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).minusMinutes(2)).insertar();
    }

    /** Mismo estado final que deja LiberacionBloqueosScheduler. */
    private void assertExpiradoPorSistema(UUID turnoId) {
        Map<String, Object> fila = fila(turnoId);
        assertThat(fila.get("estado")).isEqualTo("CANCELADO");
        assertThat(fila.get("cancelado_por")).isEqualTo("SISTEMA_EXPIRACION");
        assertThat(fila.get("motivo_cancelacion")).isEqualTo(TurnoService.MOTIVO_EXPIRACION);
        assertThat(fila.get("reembolsado")).isEqualTo(false);
    }

    private long emailsDe(UUID turnoId) {
        entityManager.flush();
        return jdbc.queryForObject("select count(*) from notificaciones_simuladas where turno_id = ?", Long.class,
                turnoId);
    }

    private Map<String, Object> fila(UUID turnoId) {
        entityManager.flush();
        return jdbc.queryForMap("select estado, cancelado_por, motivo_cancelacion, reembolsado, metodo_pago, "
                + "cliente_id from turnos where id = ?", turnoId);
    }

    private long activosDeSofia() {
        entityManager.flush();
        return jdbc.queryForObject("select count(*) from turnos where empleado_id = ? and fecha = ? "
                + "and estado not in ('CANCELADO', 'REPROGRAMADO')", Long.class, SOFIA_EMPLEADO,
                Date.valueOf(miercoles));
    }

    private String disponibilidad() {
        return "/api/v1/publico/negocios/" + NEGOCIO_BELGRANO + "/servicios/" + SRV_LIMPIEZA_FACIAL
                + "/disponibilidad?empleadoId=" + SOFIA_EMPLEADO + "&fecha=" + miercoles;
    }

    private String reserva(String hora) {
        return "{\"negocioId\":\"" + NEGOCIO_BELGRANO + "\",\"servicioId\":\"" + SRV_LIMPIEZA_FACIAL
                + "\",\"empleadoId\":\"" + SOFIA_EMPLEADO + "\",\"fecha\":\"" + miercoles + "\",\"horaInicio\":\""
                + hora + "\"}";
    }
}
