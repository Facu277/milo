package com.milo.dto.publico;

import java.util.UUID;

/** Empleado que presta un servicio, para el portal público. Sin email ni teléfono. */
public record PrestadorPublicoResponse(
        UUID id,
        String nombreCompleto,
        String especializacion) {
}
