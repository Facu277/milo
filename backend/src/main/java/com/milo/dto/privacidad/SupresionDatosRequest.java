package com.milo.dto.privacidad;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Derecho de supresión (Ley 25.326 art. 16). La anonimización es irreversible: se exige una
 * confirmación expresa ({@code "confirmo": true}). {@link Boolean} y no {@code boolean} para que
 * la ausencia del campo falle con {@code @NotNull} en vez de tomarse como {@code false}.
 */
public record SupresionDatosRequest(
        @NotNull(message = "Debés confirmar expresamente la supresión irreversible de tus datos (confirmo = true).")
        @AssertTrue(message = "Debés confirmar expresamente la supresión irreversible de tus datos (confirmo = true).")
        Boolean confirmo) {
}
