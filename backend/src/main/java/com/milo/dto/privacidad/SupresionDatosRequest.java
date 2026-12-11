package com.milo.dto.privacidad;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Derecho de supresión (Ley 25.326 art. 16). La anonimización es irreversible: se exige una
 * confirmación expresa ({@code "confirmo": true}). {@link Boolean} y no {@code boolean} para que
 * la ausencia del campo falle con {@code @NotNull} en vez de tomarse como {@code false}.
 *
 * <p>{@code passwordActual} es obligatoria y se verifica contra el hash BCrypt de la cuenta: un
 * JWT robado no alcanza para borrar los datos del titular de forma irreversible.
 */
public record SupresionDatosRequest(
        @NotNull(message = "Debés confirmar expresamente la supresión irreversible de tus datos (confirmo = true).")
        @AssertTrue(message = "Debés confirmar expresamente la supresión irreversible de tus datos (confirmo = true).")
        Boolean confirmo,

        @NotBlank(message = "Ingresá tu contraseña actual para confirmar la supresión.")
        @Size(max = 72, message = "La contraseña no puede superar los 72 caracteres.")
        String passwordActual) {

    @Override
    public String toString() {
        return "SupresionDatosRequest[confirmo=" + confirmo + ", passwordActual="
                + (passwordActual != null ? "***" : null) + "]";
    }
}
