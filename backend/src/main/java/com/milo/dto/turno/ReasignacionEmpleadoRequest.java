package com.milo.dto.turno;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Reasignación de un turno a otro prestador del negocio (mismo día y hora). */
public record ReasignacionEmpleadoRequest(
        @NotNull(message = "El empleado es obligatorio.")
        UUID empleadoId) {
}
