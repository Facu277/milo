package com.milo.dto.turno;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Inicio de checkout del CLIENTE: crea el turno en {@code PENDIENTE_PAGO} con bloqueo de 15
 * minutos. {@code empleadoId} opcional: {@code null} = "cualquier prestador disponible".
 * {@code negocioId} identifica el negocio elegido en el portal público (el cliente no
 * pertenece a ningún tenant).
 */
public record ReservaRequest(
        @NotNull(message = "El negocio es obligatorio.")
        UUID negocioId,

        @NotNull(message = "El servicio es obligatorio.")
        UUID servicioId,

        UUID empleadoId,

        @NotNull(message = "La fecha es obligatoria (yyyy-MM-dd).")
        LocalDate fecha,

        @NotNull(message = "La hora de inicio es obligatoria (HH:mm).")
        LocalTime horaInicio) {
}
