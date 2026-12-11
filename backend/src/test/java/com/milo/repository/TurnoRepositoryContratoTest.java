package com.milo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.LockModeType;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

/**
 * Los bordes temporales que viven en JPQL no se pueden ejecutar en un test unitario (sin BD).
 * Se verifica el contrato del texto de la consulta para que un cambio de {@code <} por
 * {@code <=} (o similar) rompa la suite.
 */
class TurnoRepositoryContratoTest {

    private static Method metodo(String nombre) {
        return Arrays.stream(TurnoRepository.class.getMethods())
                .filter(x -> x.getName().equals(nombre))
                .findFirst()
                .orElseThrow();
    }

    private static String jpql(String metodo) {
        return metodo(metodo).getAnnotation(Query.class).value().replaceAll("\\s+", " ");
    }

    @Test
    void liberacionSoloTomaPendientesConBloqueoEstrictamenteVencido() {
        String q = jpql("bloquearPendientesVencidos");
        assertThat(q).contains("t.estado = com.milo.domain.enums.EstadoTurno.PENDIENTE_PAGO");
        assertThat(q).contains("t.bloqueoExpiraEn < :ahora");
        assertThat(q).doesNotContain("<= :ahora");
    }

    @Test
    void liberacionPerezosaUsaElMismoBordeQueElSchedulerYSeAcotaAlNegocioEmpleadoYFecha() {
        String q = jpql("bloquearPendientesVencidosDeEmpleadoEnFecha");
        assertThat(q).contains("t.estado = com.milo.domain.enums.EstadoTurno.PENDIENTE_PAGO");
        assertThat(q).contains("t.bloqueoExpiraEn < :ahora");
        assertThat(q).doesNotContain("<= :ahora");
        assertThat(q).contains("t.negocio.id = :negocioId");
        assertThat(q).contains("t.empleado.id = :empleadoId");
        assertThat(q).contains("t.fecha = :fecha");
        // Sin comparar horas en SQL: con la JVM en UTC Hibernate corre 3 hs los parámetros LocalTime.
        // El solape '[)' lo filtra TurnoService en Java.
        assertThat(q).doesNotContain("horaInicio").doesNotContain("horaFin");
        assertThat(metodo("bloquearPendientesVencidosDeEmpleadoEnFecha").getParameterTypes())
                .doesNotContain(java.time.LocalTime.class);
        // Orden estable de toma de locks entre reservas concurrentes.
        assertThat(q).endsWith("order by t.id");
    }

    @Test
    void liberacionPerezosaTomaUnLockQueEsperaYElSchedulerSalteaLasFilasTomadas() {
        Method perezosa = metodo("bloquearPendientesVencidosDeEmpleadoEnFecha");
        assertThat(perezosa.getAnnotation(Lock.class).value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
        // Sin SKIP LOCKED: si otra transacción tiene la fila, la reserva espera y reevalúa.
        assertThat(perezosa.getAnnotation(QueryHints.class)).isNull();

        Method scheduler = metodo("bloquearPendientesVencidos");
        assertThat(scheduler.getAnnotation(Lock.class).value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
        assertThat(scheduler.getAnnotation(QueryHints.class).value())
                .anySatisfy(h -> {
                    assertThat(h.name()).isEqualTo("jakarta.persistence.lock.timeout");
                    assertThat(h.value()).isEqualTo("-2");
                });
    }

    @Test
    void disponibilidadConsideraOcupadoUnBloqueoQueVenceEnEsteInstante() {
        String q = jpql("findBloqueantes");
        assertThat(q).contains("t.bloqueoExpiraEn >= :ahora");
        assertThat(q).contains("t.estado not in (com.milo.domain.enums.EstadoTurno.CANCELADO, "
                + "com.milo.domain.enums.EstadoTurno.REPROGRAMADO)");
    }

    @Test
    void candidatosDelRecordatorioExcluyenTurnosEnEsperaDeDecision() {
        for (String metodo : new String[] {"findCandidatosRecordatorio", "findCandidatosRecordatorioDeNegocio"}) {
            String q = jpql(metodo);
            assertThat(q).as(metodo).contains("t.estado = com.milo.domain.enums.EstadoTurno.CONFIRMADO");
            assertThat(q).as(metodo).contains("t.canceladoPor is null");
        }
        assertThat(jpql("findCandidatosRecordatorioDeNegocio")).contains("t.negocio.id = :negocioId");
    }

    @Test
    void bloqueosDeEscrituraFiltranPorClienteOPorNegocio() {
        assertThat(jpql("bloquearDeCliente")).contains("t.cliente.id = :clienteId");
        assertThat(jpql("bloquearDeNegocio")).contains("t.negocio.id = :negocioId");
    }

    @Test
    void facturableExcluyeReembolsadosReprogramadosYExpirados() {
        assertThat(TurnoRepository.FACTURABLE)
                .contains("t.reembolsado = false")
                .doesNotContain("REPROGRAMADO")
                .contains("SISTEMA_EXPIRACION")
                .contains("t.metodoPago is not null");
    }
}
