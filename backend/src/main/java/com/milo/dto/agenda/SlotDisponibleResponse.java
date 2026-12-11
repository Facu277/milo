package com.milo.dto.agenda;

import java.time.LocalTime;
import java.util.UUID;

/** Horario libre reservable: {@code [horaInicio, horaFin)} con un empleado concreto. */
public record SlotDisponibleResponse(
        UUID empleadoId,
        String empleadoNombre,
        LocalTime horaInicio,
        LocalTime horaFin,
        int duracionMinutos) {
}
