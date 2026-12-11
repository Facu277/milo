package com.milo.dto.servicio;

import java.math.BigDecimal;
import java.util.UUID;

/** Servicio del negocio para el panel del ADMIN. */
public record ServicioResponse(
        UUID id,
        String nombre,
        String descripcion,
        String especializacion,
        BigDecimal montoArs,
        Integer duracionMinutos,
        boolean activo) {
}
