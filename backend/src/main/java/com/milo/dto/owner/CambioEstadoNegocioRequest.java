package com.milo.dto.owner;

import com.milo.domain.enums.EstadoNegocio;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Habilitar / deshabilitar un negocio (OWNER). {@code motivo} es obligatorio al deshabilitar
 * (docs/01 §2.1 "con registro de motivo"); se valida en {@code OwnerService}.
 */
public record CambioEstadoNegocioRequest(
        @NotNull(message = "El estado es obligatorio (HABILITADO o DESHABILITADO).")
        EstadoNegocio estado,

        @Size(max = 1000, message = "El motivo no puede superar los 1000 caracteres.")
        String motivo) {
}
