package com.milo.dto.auth;

import com.milo.dto.comun.Patrones;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Alta de cliente desde el portal público (docs/04: minimización de datos, DNI opcional,
 * consentimiento expreso obligatorio).
 *
 * <p>{@code aceptoLey25326} es {@link Boolean} (no {@code boolean}) para que la ausencia del
 * campo falle con {@code @NotNull} en lugar de tomarse como {@code false} silenciosamente.
 */
public record RegistroClienteRequest(
        @NotBlank(message = "El nombre completo es obligatorio.")
        @Size(max = 150, message = "El nombre completo no puede superar los 150 caracteres.")
        String nombreCompleto,

        @NotBlank(message = "El email es obligatorio.")
        @Email(message = "El email no tiene un formato válido.")
        @Size(max = 255, message = "El email no puede superar los 255 caracteres.")
        String email,

        @NotBlank(message = "El teléfono es obligatorio.")
        @Pattern(regexp = "^\\+?[0-9 ()-]{6,30}$",
                message = "El teléfono solo admite dígitos, espacios, guiones, paréntesis y un '+' inicial (6 a 30 caracteres).")
        String telefono,

        @Pattern(regexp = Patrones.DNI_OPCIONAL, message = Patrones.MSG_DNI)
        String dni,

        @NotBlank(message = "La contraseña es obligatoria.")
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres.")
        String password,

        @NotNull(message = "Debés aceptar la Política de Privacidad (Ley 25.326) para registrarte.")
        @AssertTrue(message = "Debés aceptar la Política de Privacidad (Ley 25.326) para registrarte.")
        Boolean aceptoLey25326) {

    /** Normaliza el email (trim + minúsculas) antes de que se valide. */
    public RegistroClienteRequest {
        email = EmailNormalizer.normalizar(email);
    }

    /** Sin datos personales ni secretos (Ley 25.326): puede terminar en logs o mensajes de error. */
    @Override
    public String toString() {
        return "RegistroClienteRequest[nombreCompleto=" + (nombreCompleto != null ? "***" : null)
                + ", email=" + (email != null ? "***" : null) + ", telefono=" + (telefono != null ? "***" : null)
                + ", dni=" + (dni != null ? "***" : null) + ", password=***, aceptoLey25326=" + aceptoLey25326 + "]";
    }
}
