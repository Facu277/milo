package com.milo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Contrato textual de las consultas JPQL de la supresión/rectificación ARCO (docs/04 §1.5). No
 * reemplaza un test de integración contra PostgreSQL: solo fija qué columnas toca cada bulk update.
 */
class PrivacidadRepositoriosContratoTest {

    private static Method metodo(Class<?> repo, String nombre) {
        return Arrays.stream(repo.getMethods()).filter(m -> m.getName().equals(nombre)).findFirst().orElseThrow();
    }

    private static String jpql(Class<?> repo, String nombre) {
        return metodo(repo, nombre).getAnnotation(Query.class).value().replaceAll("\\s+", " ");
    }

    private static String clausulaSet(String q) {
        return q.substring(q.indexOf(" set ") + 5, q.indexOf(" where "));
    }

    @Test
    void disociarNotificacionesSoloReemplazaDestinatarioYCuerpo() {
        String q = jpql(NotificacionSimuladaRepository.class, "disociarDeCliente");
        String set = clausulaSet(q);
        assertThat(q).startsWith("update NotificacionSimulada");
        assertThat(set).contains("n.destinatarioEmail = :emailAnonimo").contains("n.cuerpoHtml = :cuerpoNeutro");
        assertThat(set).doesNotContain("tipoEvento").doesNotContain("asunto").doesNotContain("turno")
                .doesNotContain("enviadoAt").doesNotContain("negocio");
        assertThat(q).contains("t.cliente.id = :clienteId").contains("lower(n.destinatarioEmail) = :emailAnterior");
        assertThat(metodo(NotificacionSimuladaRepository.class, "disociarDeCliente").getAnnotation(Modifying.class))
                .isNotNull();
    }

    @Test
    void reasignarDestinatarioSoloCambiaElEmailDeLasNotificacionesDelCliente() {
        String q = jpql(NotificacionSimuladaRepository.class, "reasignarDestinatario");
        assertThat(clausulaSet(q)).isEqualTo("n.destinatarioEmail = :nuevo");
        assertThat(q).contains("lower(n.destinatarioEmail) = :anterior").contains("t.cliente.id = :clienteId");
    }

    @Test
    void limpiarNotasAfectaTodosLosVinculosDelClienteSinFiltrarPorNegocio() {
        String q = jpql(ClienteNegocioRepository.class, "limpiarNotasDeCliente");
        assertThat(clausulaSet(q)).isEqualTo("cn.notasInternas = null");
        assertThat(q).contains("cn.id.clienteId = :clienteId").doesNotContain("negocio");
    }

    @Test
    void neutralizarComprobantesNoConservaElNombreElegidoPorElCliente() {
        String q = jpql(TurnoRepository.class, "disociarComprobantesDeCliente");
        String set = clausulaSet(q);
        assertThat(set).startsWith("t.comprobanteUrl = concat(:prefijo, t.codigoReserva, '/comprobante-suprimido')");
        assertThat(set).doesNotContain("montoArs").doesNotContain("estado").doesNotContain("metodoPago");
        assertThat(q).contains("t.cliente.id = :clienteId").contains("t.comprobanteUrl is not null");
    }

    @Test
    void disociarMotivosSoloReemplazaElMotivoEscritoPorElClienteYPreservaLosTextosDelSistema() {
        String q = jpql(TurnoRepository.class, "disociarMotivosEscritosPorCliente");
        assertThat(q).startsWith("update Turno");
        assertThat(clausulaSet(q)).isEqualTo("t.motivoCancelacion = :neutro");
        assertThat(q).contains("t.cliente.id = :clienteId")
                .contains("t.canceladoPor = com.milo.domain.enums.CanceladoPor.CLIENTE")
                .contains("t.motivoCancelacion is not null")
                .contains("t.motivoCancelacion not in :textosSistema");
        assertThat(metodo(TurnoRepository.class, "disociarMotivosEscritosPorCliente").getAnnotation(Modifying.class)
                .flushAutomatically()).isTrue();
    }

    @Test
    void motivosDelNegocioSoloIncluyeLosRedactadosPorEmpleadoOAdmin() {
        String q = jpql(TurnoRepository.class, "findConMotivoDelNegocioDeCliente");
        assertThat(q).contains("t.cliente.id = :clienteId").contains("t.motivoCancelacion is not null")
                .contains("CanceladoPor.EMPLEADO").contains("CanceladoPor.ADMIN")
                .doesNotContain("CanceladoPor.CLIENTE").doesNotContain("SISTEMA_EXPIRACION");
    }

    @Test
    void noTerminalesDeClienteIncluyePendienteConfirmadoYEnCurso() {
        String q = jpql(TurnoRepository.class, "bloquearNoTerminalesDeCliente");
        assertThat(q).contains("PENDIENTE_PAGO").contains("CONFIRMADO").contains("EN_CURSO")
                .doesNotContain("FINALIZADO").doesNotContain("REPROGRAMADO").contains("t.cliente.id = :clienteId");
    }

    @Test
    void sesionVigenteDelClienteExigeEmailActualYNoAnonimizado() {
        String q = jpql(ClienteRepository.class, "existsVigenteByIdAndEmail");
        assertThat(q).contains("c.id = :id").contains("lower(c.email) = :email").contains("c.anonimizado = false");
    }
}
