package com.milo.dto.negocio;

import com.milo.domain.enums.EstadoNegocio;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Configuración completa del negocio, visible solo para su propio ADMIN. */
public record NegocioConfiguracionResponse(
        UUID id,
        String nombre,
        String rubro,
        String descripcion,
        String direccionLocal,
        String telefono,
        String email,
        int cantidadEmpleados,
        boolean duracionDefinidaPorAdmin,
        EstadoNegocio estado,
        String cbu,
        String cbuAlias,
        String mpPublicKey,
        boolean aceptoLey25326,
        OffsetDateTime fechaConsentimiento,
        OffsetDateTime createdAt) {
}
