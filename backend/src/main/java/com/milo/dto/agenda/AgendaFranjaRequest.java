package com.milo.dto.agenda;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Franja laboral de un empleado (alta o edición).
 *
 * @param servicioId                   {@code null} = la franja vale para todos los servicios
 *                                     habilitados del empleado (solo si la duración la define
 *                                     el Admin); obligatorio en modo flexible
 * @param diaSemana                    ISO-8601: 1 = lunes ... 7 = domingo
 * @param horaInicio                   formato {@code HH:mm}
 * @param horaFin                      formato {@code HH:mm}, posterior a {@code horaInicio}
 * @param intervaloMinutos             buffer entre turnos; por defecto 0
 * @param duracionPersonalizadaMinutos obligatoria si el negocio tiene
 *                                     {@code duracionDefinidaPorAdmin = false}
 */
public record AgendaFranjaRequest(
        UUID servicioId,

        @NotNull(message = "El día de la semana es obligatorio (1 = lunes ... 7 = domingo).")
        @Min(value = 1, message = "El día de la semana debe estar entre 1 (lunes) y 7 (domingo).")
        @Max(value = 7, message = "El día de la semana debe estar entre 1 (lunes) y 7 (domingo).")
        Integer diaSemana,

        @NotNull(message = "La hora de inicio es obligatoria (HH:mm).")
        LocalTime horaInicio,

        @NotNull(message = "La hora de fin es obligatoria (HH:mm).")
        LocalTime horaFin,

        @PositiveOrZero(message = "El intervalo entre turnos no puede ser negativo.")
        @Max(value = 240, message = "El intervalo entre turnos no puede superar los 240 minutos.")
        Integer intervaloMinutos,

        @Positive(message = "La duración personalizada debe ser mayor a 0 minutos.")
        @Max(value = 720, message = "La duración personalizada no puede superar los 720 minutos.")
        Integer duracionPersonalizadaMinutos) {
}
