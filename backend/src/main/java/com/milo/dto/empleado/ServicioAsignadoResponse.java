package com.milo.dto.empleado;

import java.util.UUID;

/**
 * Servicio habilitado para un empleado ({@code empleado_servicio}).
 *
 * @param duracionMinutos duración fija del servicio (null si el negocio la delega en el empleado)
 */
public record ServicioAsignadoResponse(
        UUID servicioId,
        String nombre,
        Integer duracionMinutos,
        boolean activo) {
}
