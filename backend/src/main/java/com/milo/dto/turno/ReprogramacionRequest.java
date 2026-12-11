package com.milo.dto.turno;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Nuevo horario para reprogramar un turno (mismo servicio, mismo pago). {@code empleadoId}
 * opcional: {@code null} = cualquier prestador habilitado con ese horario libre.
 */
public record ReprogramacionRequest(
        @NotNull(message = "La nueva fecha es obligatoria (yyyy-MM-dd).")
        LocalDate fecha,

        @NotNull(message = "La nueva hora de inicio es obligatoria (HH:mm).")
        LocalTime horaInicio,

        UUID empleadoId) {
}
