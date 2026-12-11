package com.milo.dto.publico;

import java.util.UUID;

/**
 * Datos públicos de un negocio HABILITADO. Sin CBU, alias, clave de Mercado Pago, estado,
 * motivo de suspensión ni datos de consentimiento.
 */
public record NegocioPublicoResponse(
        UUID id,
        String nombre,
        String rubro,
        String descripcion,
        String direccionLocal,
        String telefono,
        String email) {
}
