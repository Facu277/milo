package com.milo.domain.enums;

import static com.milo.domain.enums.EstadoTurno.CANCELADO;
import static com.milo.domain.enums.EstadoTurno.CONFIRMADO;
import static com.milo.domain.enums.EstadoTurno.EN_CURSO;
import static com.milo.domain.enums.EstadoTurno.FINALIZADO;
import static com.milo.domain.enums.EstadoTurno.PENDIENTE_PAGO;
import static com.milo.domain.enums.EstadoTurno.REPROGRAMADO;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Matriz completa 6 x 6 de la máquina de estados (docs/02 §3, CLAUDE.md §5): sin estado
 * "Pendiente a Confirmar"; PENDIENTE_PAGO pasa directo a CONFIRMADO.
 */
class EstadoTurnoTest {

    /** Única especificación de transiciones válidas, escrita a partir del doc (no del código). */
    private static final Map<EstadoTurno, Set<EstadoTurno>> VALIDAS = Map.of(
            PENDIENTE_PAGO, EnumSet.of(CONFIRMADO, CANCELADO),
            CONFIRMADO, EnumSet.of(EN_CURSO, REPROGRAMADO, CANCELADO),
            EN_CURSO, EnumSet.of(FINALIZADO),
            FINALIZADO, EnumSet.noneOf(EstadoTurno.class),
            REPROGRAMADO, EnumSet.noneOf(EstadoTurno.class),
            CANCELADO, EnumSet.noneOf(EstadoTurno.class));

    static Stream<Arguments> matrizCompleta() {
        List<Arguments> casos = new ArrayList<>();
        for (EstadoTurno origen : EstadoTurno.values()) {
            for (EstadoTurno destino : EstadoTurno.values()) {
                casos.add(Arguments.of(origen, destino, VALIDAS.get(origen).contains(destino)));
            }
        }
        return casos.stream();
    }

    @ParameterizedTest(name = "{0} -> {1} permitido={2}")
    @MethodSource("matrizCompleta")
    void matrizDeTransiciones(EstadoTurno origen, EstadoTurno destino, boolean esperado) {
        assertThat(origen.puedeTransicionarA(destino)).isEqualTo(esperado);
        assertThat(origen.transicionesValidas().contains(destino)).isEqualTo(esperado);
    }

    @Test
    void existenExactamenteLosSeisEstadosDelDoc() {
        assertThat(EstadoTurno.values()).containsExactly(PENDIENTE_PAGO, CONFIRMADO, EN_CURSO, FINALIZADO,
                REPROGRAMADO, CANCELADO);
    }

    @Test
    @DisplayName("PENDIENTE_PAGO pasa directo a CONFIRMADO (sin estado intermedio)")
    void pendientePagoPasaDirectoAConfirmado() {
        assertThat(PENDIENTE_PAGO.transicionesValidas()).containsExactlyInAnyOrder(CONFIRMADO, CANCELADO);
    }

    @Test
    void finalizadoSoloDesdeEnCurso() {
        for (EstadoTurno origen : EstadoTurno.values()) {
            assertThat(origen.puedeTransicionarA(FINALIZADO)).as(origen + " -> FINALIZADO").isEqualTo(origen == EN_CURSO);
        }
    }

    @Test
    void enCursoSoloDesdeConfirmado() {
        for (EstadoTurno origen : EstadoTurno.values()) {
            assertThat(origen.puedeTransicionarA(EN_CURSO)).as(origen + " -> EN_CURSO").isEqualTo(origen == CONFIRMADO);
        }
    }

    @ParameterizedTest
    @EnumSource(value = EstadoTurno.class, names = {"FINALIZADO", "REPROGRAMADO", "CANCELADO"})
    void estadosTerminales(EstadoTurno estado) {
        assertThat(estado.esTerminal()).isTrue();
        assertThat(estado.transicionesValidas()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = EstadoTurno.class, names = {"PENDIENTE_PAGO", "CONFIRMADO", "EN_CURSO"})
    void estadosNoTerminales(EstadoTurno estado) {
        assertThat(estado.esTerminal()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(EstadoTurno.class)
    void destinoNuloNuncaEsValido(EstadoTurno estado) {
        assertThat(estado.puedeTransicionarA(null)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(EstadoTurno.class)
    void transicionesValidasDevuelveCopiaIndependiente(EstadoTurno estado) {
        Set<EstadoTurno> copia = estado.transicionesValidas();
        copia.add(FINALIZADO);
        assertThat(estado.transicionesValidas()).isEqualTo(VALIDAS.get(estado));
    }
}
