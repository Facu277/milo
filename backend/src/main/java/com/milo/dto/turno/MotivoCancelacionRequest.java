package com.milo.dto.turno;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cancelación por emergencia del prestador o por el ADMIN: motivo obligatorio (docs/03 §2). */
public record MotivoCancelacionRequest(
        @NotBlank(message = "El motivo de la cancelación es obligatorio.")
        @Size(max = 1000, message = "El motivo no puede superar los 1000 caracteres.")
        String motivo) {
}
