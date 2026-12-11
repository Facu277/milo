package com.milo.domain.enums;

/**
 * Estados válidos del turno (turnos.estado). No existe estado intermedio de confirmación manual.
 */
public enum EstadoTurno {
    PENDIENTE_PAGO,
    CONFIRMADO,
    EN_CURSO,
    FINALIZADO,
    REPROGRAMADO,
    CANCELADO
}
