package com.milo.dto.empleado;

import com.milo.domain.enums.RolSistema;
import java.util.List;
import java.util.UUID;

/** Usuario del negocio para el panel del ADMIN. Nunca incluye {@code passwordHash}. */
public record EmpleadoResponse(
        UUID id,
        String nombreCompleto,
        String email,
        String telefono,
        RolSistema rol,
        String especializacion,
        boolean activo,
        List<ServicioAsignadoResponse> servicios) {
}
