package com.milo.service;

import static com.milo.support.SeedIds.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.milo.config.ClockConfig;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.dto.agenda.SlotDisponibleResponse;
import com.milo.dto.turno.ReservaRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.exception.SlotNoDisponibleException;
import com.milo.support.IntegracionTestBase;
import com.milo.support.TurnoSql;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Concurrencia REAL (docs/02 §2): dos clientes reservan el mismo horario en simultáneo, cada uno
 * en su hilo y su propia transacción de {@link TurnoService#iniciarReserva}. Exactamente una
 * reserva prospera y la otra recibe {@link SlotNoDisponibleException} (409), ya sea porque la
 * disponibilidad ya la ve ocupada o porque PostgreSQL ({@code uk_turnos_slot_activo} /
 * {@code ex_turnos_sin_solapamiento}) rechaza el segundo INSERT.
 *
 * <p>Sin {@code @Transactional}: las reservas se confirman y se eliminan en {@link #limpiar()}.
 * El resultado no depende del orden en que el planificador ejecute los hilos (no es flaky): en
 * cualquier intercalado el invariante es "una sola reserva activa por slot".
 */
@DisplayName("Reservas concurrentes del mismo slot (PostgreSQL real, dos transacciones)")
class ReservaConcurrenteIT extends IntegracionTestBase {

    static final int RONDAS = 5;

    @Autowired
    TurnoService turnoService;

    @Autowired
    AgendaService agendaService;

    ExecutorService pool;
    final List<LocalDate> fechasUsadas = new ArrayList<>();

    @BeforeEach
    void crearPool() {
        pool = Executors.newFixedThreadPool(2);
    }

    @AfterEach
    void limpiar() throws InterruptedException {
        pool.shutdownNow();
        pool.awaitTermination(10, TimeUnit.SECONDS);
        fechasUsadas.forEach(this::borrarReservasDe);
    }

    private void borrarReservasDe(LocalDate fecha) {
        jdbc.update("delete from turnos where fecha = ? and codigo_reserva not in "
                + "('TRN-101', 'TRN-102', 'TRN-103', 'TRN-104', 'TRN-105')", java.sql.Date.valueOf(fecha));
    }

    @Test
    void dosReservasSimultaneasDelMismoSlotExactamenteUnaExitosa() throws Exception {
        for (int ronda = 0; ronda < RONDAS; ronda++) {
            LocalDate fecha = miercolesDentroDeSemanas(3 + ronda);
            SlotDisponibleResponse slot = primerSlot(SRV_LIMPIEZA_FACIAL, fecha);
            ReservaRequest request = new ReservaRequest(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL, SOFIA_EMPLEADO, fecha,
                    slot.horaInicio());

            List<Object> resultados = carrera(
                    () -> reservarComo(cliente(JUAN_CLIENTE, EMAIL_JUAN), request),
                    () -> reservarComo(cliente(FLOR_CLIENTE, EMAIL_FLOR), request));

            assertThat(resultados).filteredOn(TurnoResponse.class::isInstance).as("ronda %d", ronda).hasSize(1);
            assertThat(resultados).filteredOn(SlotNoDisponibleException.class::isInstance).as("ronda %d", ronda)
                    .hasSize(1);
            assertThat(turnosActivos(fecha)).as("ronda %d", ronda).isEqualTo(1);
            TurnoResponse ganador = (TurnoResponse) resultados.stream().filter(TurnoResponse.class::isInstance)
                    .findFirst().orElseThrow();
            assertThat(ganador.estado().name()).isEqualTo("PENDIENTE_PAGO");
            assertThat(ganador.bloqueoExpiraEn()).isNotNull();
            // El checkout ganador queda confirmado en la BD con su bloqueo vigente: sin borrarlo,
            // un mismo cliente que gane 4 de las 5 rondas chocaría con el límite de reservas
            // pendientes (milo.reserva.max-pendientes-por-cliente = 3) y el test sería flaky.
            borrarReservasDe(fecha);
        }
    }

    @Test
    void reservasSimultaneasConSolapeParcialDeDistintosServiciosExactamenteUnaExitosa() throws Exception {
        // Mismo prestador, distinto servicio y distinto inicio: Lifting 10:00-10:50 vs Limpieza
        // Facial 10:10-11:10. El índice único no los ve (inicios distintos): solo la exclusion
        // constraint (o la disponibilidad, si un hilo confirmó antes) puede impedir el doble turno.
        LocalDate fecha = miercolesDentroDeSemanas(10);
        LocalTime inicioLifting = LocalTime.of(10, 0);
        LocalTime inicioLimpieza = LocalTime.of(10, 10);
        assertThat(slotsDe(SRV_LIFTING, fecha)).contains(inicioLifting);
        assertThat(slotsDe(SRV_LIMPIEZA_FACIAL, fecha)).contains(inicioLimpieza);

        List<Object> resultados = carrera(
                () -> reservarComo(cliente(JUAN_CLIENTE, EMAIL_JUAN),
                        new ReservaRequest(NEGOCIO_BELGRANO, SRV_LIFTING, SOFIA_EMPLEADO, fecha, inicioLifting)),
                () -> reservarComo(cliente(FLOR_CLIENTE, EMAIL_FLOR),
                        new ReservaRequest(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL, SOFIA_EMPLEADO, fecha,
                                inicioLimpieza)));

        assertThat(resultados).filteredOn(TurnoResponse.class::isInstance).hasSize(1);
        assertThat(resultados).filteredOn(SlotNoDisponibleException.class::isInstance).hasSize(1);
        assertThat(turnosActivos(fecha)).isEqualTo(1);
    }

    // ------------------------------------------------------------------
    // Liberación perezosa de un checkout vencido (docs/02 §2.4)
    // ------------------------------------------------------------------

    @Test
    void dosReservasSimultaneasSobreUnCheckoutVencidoExactamenteUnaExitosaYElVencidoSeCancelaUnaVez()
            throws Exception {
        for (int ronda = 0; ronda < RONDAS; ronda++) {
            LocalDate fecha = miercolesDentroDeSemanas(12 + ronda);
            SlotDisponibleResponse slot = primerSlot(SRV_LIMPIEZA_FACIAL, fecha);
            UUID vencido = checkoutVencidoDeTomas(fecha, slot);
            ReservaRequest request = new ReservaRequest(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL, SOFIA_EMPLEADO, fecha,
                    slot.horaInicio());

            List<Object> resultados = carrera(
                    () -> reservarComo(cliente(JUAN_CLIENTE, EMAIL_JUAN), request),
                    () -> reservarComo(cliente(FLOR_CLIENTE, EMAIL_FLOR), request));

            assertThat(resultados).filteredOn(TurnoResponse.class::isInstance).as("ronda %d", ronda).hasSize(1);
            assertThat(resultados).filteredOn(SlotNoDisponibleException.class::isInstance).as("ronda %d", ronda)
                    .hasSize(1);
            assertThat(turnosActivos(fecha)).as("ronda %d", ronda).isEqualTo(1);
            assertExpiradoPorSistema(vencido, ronda);
            borrarReservasDe(fecha);
        }
    }

    @Test
    void schedulerYReservaSimultaneosSobreElMismoVencidoLaReservaSiempreProspera() throws Exception {
        // Si el scheduler toma la fila primero, la reserva ESPERA su commit (FOR UPDATE sin SKIP
        // LOCKED) y la reevalúa ya CANCELADA; si la toma la reserva, el scheduler la saltea (SKIP
        // LOCKED). En ningún intercalado hay 409 espurio ni doble procesamiento.
        for (int ronda = 0; ronda < RONDAS; ronda++) {
            LocalDate fecha = miercolesDentroDeSemanas(20 + ronda);
            SlotDisponibleResponse slot = primerSlot(SRV_LIMPIEZA_FACIAL, fecha);
            UUID vencido = checkoutVencidoDeTomas(fecha, slot);
            ReservaRequest request = new ReservaRequest(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL, SOFIA_EMPLEADO, fecha,
                    slot.horaInicio());

            List<Object> resultados = carrera(
                    () -> turnoService.liberarBloqueosVencidos(),
                    () -> reservarComo(cliente(JUAN_CLIENTE, EMAIL_JUAN), request));

            assertThat(resultados.get(1)).as("ronda %d", ronda).isInstanceOf(TurnoResponse.class);
            assertThat(turnosActivos(fecha)).as("ronda %d", ronda).isEqualTo(1);
            assertExpiradoPorSistema(vencido, ronda);
            borrarReservasDe(fecha);
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** Checkout de Tomás en el slot, confirmado en la BD con el bloqueo vencido hace 2 minutos. */
    private UUID checkoutVencidoDeTomas(LocalDate fecha, SlotDisponibleResponse slot) {
        UUID id = TurnoSql.turno(jdbc).cliente(TOMAS_CLIENTE).fecha(fecha).horario(slot.horaInicio(), slot.horaFin())
                .estado("PENDIENTE_PAGO").metodoPago(null)
                .bloqueo(OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).minusMinutes(2)).insertar();
        // La disponibilidad ya lo ignora (precondición del 409 espurio original).
        assertThat(slotsDe(SRV_LIMPIEZA_FACIAL, fecha)).contains(slot.horaInicio());
        return id;
    }

    private void assertExpiradoPorSistema(UUID turnoId, int ronda) {
        Map<String, Object> fila = jdbc.queryForMap(
                "select estado, cancelado_por, motivo_cancelacion from turnos where id = ?", turnoId);
        assertThat(fila.get("estado")).as("ronda %d", ronda).isEqualTo("CANCELADO");
        assertThat(fila.get("cancelado_por")).as("ronda %d", ronda).isEqualTo("SISTEMA_EXPIRACION");
        assertThat(fila.get("motivo_cancelacion")).as("ronda %d", ronda).isEqualTo(TurnoService.MOTIVO_EXPIRACION);
    }

    interface Reserva {
        Object ejecutar() throws Exception;
    }

    /** Lanza ambas reservas a la vez (barrera) y devuelve el resultado o la excepción de cada una. */
    private List<Object> carrera(Reserva a, Reserva b) throws Exception {
        CyclicBarrier largada = new CyclicBarrier(2);
        Future<Object> fa = pool.submit(() -> correr(largada, a));
        Future<Object> fb = pool.submit(() -> correr(largada, b));
        return List.of(fa.get(60, TimeUnit.SECONDS), fb.get(60, TimeUnit.SECONDS));
    }

    private static Object correr(CyclicBarrier largada, Reserva reserva) throws Exception {
        largada.await(30, TimeUnit.SECONDS);
        try {
            return reserva.ejecutar();
        } catch (SlotNoDisponibleException ex) {
            return ex;
        }
    }

    private TurnoResponse reservarComo(UsuarioAutenticado usuario, ReservaRequest request) {
        autenticarComo(usuario);
        try {
            return turnoService.iniciarReserva(request);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private LocalDate miercolesDentroDeSemanas(int semanas) {
        LocalDate fecha = hoy().plusWeeks(semanas).with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));
        fechasUsadas.add(fecha);
        assertThat(turnosActivos(fecha)).as("fecha %s libre", fecha).isZero();
        return fecha;
    }

    private SlotDisponibleResponse primerSlot(UUID servicioId, LocalDate fecha) {
        return agendaService.calcularDisponibilidad(NEGOCIO_BELGRANO, servicioId, SOFIA_EMPLEADO, fecha).slots()
                .getFirst();
    }

    private List<LocalTime> slotsDe(UUID servicioId, LocalDate fecha) {
        return agendaService.calcularDisponibilidad(NEGOCIO_BELGRANO, servicioId, SOFIA_EMPLEADO, fecha).slots()
                .stream().map(SlotDisponibleResponse::horaInicio).toList();
    }

    private long turnosActivos(LocalDate fecha) {
        return jdbc.queryForObject("select count(*) from turnos where empleado_id = ? and fecha = ? "
                + "and estado not in ('CANCELADO', 'REPROGRAMADO')", Long.class, SOFIA_EMPLEADO,
                java.sql.Date.valueOf(fecha));
    }
}
