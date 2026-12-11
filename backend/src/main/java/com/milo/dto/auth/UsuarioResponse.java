package com.milo.dto.auth;

import com.milo.domain.enums.RolSistema;
import java.util.UUID;

/**
 * Datos básicos del usuario autenticado. Nunca incluye {@code passwordHash}.
 * {@code negocioId} y {@code negocioNombre} solo se informan para ADMIN/EMPLEADO.
 */
public record UsuarioResponse(
        UUID id,
        String nombre,
        String email,
        RolSistema rol,
        UUID negocioId,
        String negocioNombre) {
}
