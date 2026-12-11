package com.milo.dto.comun;

import jakarta.validation.constraints.NotNull;

/** Activación / desactivación (baja lógica) de un recurso: servicio o usuario del negocio. */
public record CambioActivoRequest(
        @NotNull(message = "Indicá si el recurso queda activo (true) o inactivo (false).")
        Boolean activo) {
}
