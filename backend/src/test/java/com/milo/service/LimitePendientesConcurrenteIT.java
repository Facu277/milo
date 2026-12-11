package com.milo.service;

import static com.milo.support.SeedIds.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.milo.dto.agenda.SlotDisponibleResponse;
import com.milo.dto.turno.ReservaRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.exception.ConflictoException;
import com.milo.support.IntegracionTestBase;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * N5: el límite de checkouts abiertos por cliente ({@code milo.reserva.max-pendientes-por-cliente}
 * = 3) se respeta aunque el MISMO cliente inicie varias reservas en simultáneo, cada una en su hilo
 * y su transacción. {@link TurnoService#iniciarReserva} toma el {@code FOR UPDATE} del cliente antes
 * de contar: las transacciones se serializan y cada una ve los checkouts que confirmaron las
 * anteriores. Sin el lock, todas leerían el mismo conteo (0) y prosperarían las seis.
 *
 * <p>Slots en fechas distintas (sin choque de agenda): la única causa de rechazo es el límite. Sin
 * {@code @Transactional}: las reservas se confirman y se borran al terminar.
 */
@DisplayName("Límite de checkouts pendientes con reservas concurrentes del mismo cliente")
class LimitePendientesConcurrenteIT extends IntegracionTestBase {

    static final int HILOS = 6;
    static final int MAXIMO = 3;

    @Autowired
    TurnoService turnoService;

    @Autowired
    AgendaService agendaService;

    ExecutorService pool;
    final List<LocalDate> fechasUsadas = new ArrayList<>();

    @AfterEach
    void limpiar() throws InterruptedException {
        if (pool != null) {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
        }
        for (LocalDate fecha : fechasUsadas) {
            jdbc.update("delete from turnos where fecha = ? and cliente_id = ? and codigo_reserva not in "
                    + "('TRN-101', 'TRN-102', 'TRN-103', 'TRN-104', 'TRN-105')", java.sql.Date.valueOf(fecha),
                    FLOR_CLIENTE);
        }
    }

    @Test
    void seisReservasSimultaneasDelMismoClienteSoloProsperanTres() throws Exception {
        assertThat(pendientesVigentes()).as("Flor sin checkouts abiertos al empezar").isZero();
        List<ReservaRequest> requests = new ArrayList<>();
        for (int i = 0; i < HILOS; i++) {
            LocalDate fecha = hoy().plusWeeks(30 + i).with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));
            fechasUsadas.add(fecha);
            SlotDisponibleResponse slot = agendaService
                    .calcularDisponibilidad(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL, SOFIA_EMPLEADO, fecha).slots()
                    .getFirst();
            requests.add(new ReservaRequest(NEGOCIO_BELGRANO, SRV_LIMPIEZA_FACIAL, SOFIA_EMPLEADO, fecha,
                    slot.horaInicio()));
        }

        pool = Executors.newFixedThreadPool(HILOS);
        CyclicBarrier largada = new CyclicBarrier(HILOS);
        List<Future<Object>> futuros = new ArrayList<>();
        for (ReservaRequest request : requests) {
            futuros.add(pool.submit(() -> reservar(largada, request)));
        }
        List<Object> resultados = new ArrayList<>();
        for (Future<Object> f : futuros) {
            resultados.add(f.get(60, TimeUnit.SECONDS));
        }

        assertThat(resultados).filteredOn(TurnoResponse.class::isInstance).hasSize(MAXIMO);
        assertThat(resultados).filteredOn(ConflictoException.class::isInstance).hasSize(HILOS - MAXIMO)
                .allSatisfy(e -> assertThat(((ConflictoException) e).getCodigo())
                        .isEqualTo("LIMITE_RESERVAS_PENDIENTES"));
        assertThat(pendientesVigentes()).isEqualTo(MAXIMO);
    }

    private Object reservar(CyclicBarrier largada, ReservaRequest request) throws Exception {
        autenticarComo(cliente(FLOR_CLIENTE, EMAIL_FLOR));
        try {
            largada.await(30, TimeUnit.SECONDS);
            return turnoService.iniciarReserva(request);
        } catch (ConflictoException ex) {
            return ex;
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private long pendientesVigentes() {
        return jdbc.queryForObject("select count(*) from turnos where cliente_id = ? and estado = 'PENDIENTE_PAGO' "
                + "and bloqueo_expira_en >= ?", Long.class, FLOR_CLIENTE, OffsetDateTime.now());
    }
}
