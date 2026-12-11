package com.milo.dto.publico;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Servicio activo en el portal público.
 *
 * @param duracionMinutos solo si el negocio define la duración por servicio; si es flexible
 *                        por empleado es {@code null} (la informa cada slot de disponibilidad)
 */
public record ServicioPublicoResponse(
        UUID id,
        String nombre,
        String descripcion,
        String especializacion,
        BigDecimal montoArs,
        Integer duracionMinutos) {
}
