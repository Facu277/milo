package com.milo.dto.agenda;

import java.time.LocalTime;
import java.util.UUID;

/**
 * Franja de agenda.
 *
 * @param servicioId              {@code null} = todos los servicios habilitados del empleado
 * @param duracionEfectivaMinutos duración que se usa para calcular slots según la regla dual
 *                                (null si la franja es genérica y depende de cada servicio)
 */
public record AgendaFranjaResponse(
        UUID id,
        UUID empleadoId,
        String empleadoNombre,
        UUID servicioId,
        String servicioNombre,
        int diaSemana,
        LocalTime horaInicio,
        LocalTime horaFin,
        int intervaloMinutos,
        Integer duracionPersonalizadaMinutos,
        Integer duracionEfectivaMinutos) {
}
