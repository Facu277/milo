package com.milo.domain.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * Estados válidos del turno (turnos.estado). No existe estado intermedio de confirmación manual.
 *
 * <p>Máquina de estados (docs/02 §3), ÚNICA fuente de verdad de las transiciones:
 * <ul>
 *   <li>{@code PENDIENTE_PAGO → CONFIRMADO | CANCELADO}</li>
 *   <li>{@code CONFIRMADO → EN_CURSO | REPROGRAMADO | CANCELADO}</li>
 *   <li>{@code EN_CURSO → FINALIZADO}</li>
 *   <li>{@code FINALIZADO}, {@code REPROGRAMADO} y {@code CANCELADO} son terminales.</li>
 * </ul>
 * Un turno que nace {@code CONFIRMADO} (reprogramación o alta manual del ADMIN) es una
 * creación, no una transición.
 */
public enum EstadoTurno {
    PENDIENTE_PAGO,
    CONFIRMADO,
    EN_CURSO,
    FINALIZADO,
    REPROGRAMADO,
    CANCELADO;

    /** Estados destino permitidos desde este estado (vacío si es terminal). */
    public Set<EstadoTurno> transicionesValidas() {
        return switch (this) {
            case PENDIENTE_PAGO -> EnumSet.of(CONFIRMADO, CANCELADO);
            case CONFIRMADO -> EnumSet.of(EN_CURSO, REPROGRAMADO, CANCELADO);
            case EN_CURSO -> EnumSet.of(FINALIZADO);
            case FINALIZADO, REPROGRAMADO, CANCELADO -> EnumSet.noneOf(EstadoTurno.class);
        };
    }

    public boolean puedeTransicionarA(EstadoTurno destino) {
        return destino != null && transicionesValidas().contains(destino);
    }

    public boolean esTerminal() {
        return transicionesValidas().isEmpty();
    }
}
