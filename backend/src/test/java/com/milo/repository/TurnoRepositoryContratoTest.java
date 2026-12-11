package com.milo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

/**
 * Los bordes temporales que viven en JPQL no se pueden ejecutar en un test unitario (sin BD).
 * Se verifica el contrato del texto de la consulta para que un cambio de {@code <} por
 * {@code <=} (o similar) rompa la suite.
 */
class TurnoRepositoryContratoTest {

    private static String jpql(String metodo) {
        Method m = Arrays.stream(TurnoRepository.class.getMethods())
                .filter(x -> x.getName().equals(metodo))
                .findFirst()
                .orElseThrow();
        return m.getAnnotation(Query.class).value().replaceAll("\\s+", " ");
    }

    @Test
    void liberacionSoloTomaPendientesConBloqueoEstrictamenteVencido() {
        String q = jpql("bloquearPendientesVencidos");
        assertThat(q).contains("t.estado = com.milo.domain.enums.EstadoTurno.PENDIENTE_PAGO");
        assertThat(q).contains("t.bloqueoExpiraEn < :ahora");
        assertThat(q).doesNotContain("<= :ahora");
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
