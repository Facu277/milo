package com.milo.dto.privacidad;

import com.milo.dto.auth.EmailNormalizer;
import com.milo.dto.comun.Patrones;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Derecho de rectificación / actualización (Ley 25.326 art. 16). Todos los campos son
 * opcionales ({@code null} = no se modifica), pero debe venir al menos uno; los informados no
 * pueden estar en blanco. El email se normaliza (trim + minúsculas) antes de validarse.
 *
 * <p><b>Reautenticación:</b> si el email cambia, {@code passwordActual} es obligatoria y se
 * verifica contra el hash BCrypt de la cuenta (el email es la credencial de login: con un JWT
 * robado no alcanza para apropiarse de la cuenta). No cuenta como dato a rectificar.
 *
 * <p>{@code dni} usa la misma regla que el registro ({@link Patrones#DNI_OPCIONAL}: 7 u 8
 * dígitos sin puntos). Como el DNI es opcional (minimización, docs/04 §1.2), la cadena vacía
 * {@code ""} significa "quitar el DNI informado" y deja la columna en {@code null}.
 */
public record RectificacionDatosRequest(
        @Pattern(regexp = "(?s).*\\S.*", message = "El nombre completo no puede estar vacío.")
        @Size(max = 150, message = "El nombre completo no puede superar los 150 caracteres.")
        String nombreCompleto,

        @Pattern(regexp = "^\\+?[0-9 ()-]{6,30}$",
                message = "El teléfono solo admite dígitos, espacios, guiones, paréntesis y un '+' inicial (6 a 30 caracteres).")
        String telefono,

        @Pattern(regexp = "(?s).*\\S.*", message = "El email no puede estar vacío.")
        @Email(message = "El email no tiene un formato válido.")
        @Size(max = 255, message = "El email no puede superar los 255 caracteres.")
        String email,

        @Pattern(regexp = Patrones.DNI_OPCIONAL, message = Patrones.MSG_DNI)
        String dni,

        @Size(max = 72, message = "La contraseña no puede superar los 72 caracteres.")
        String passwordActual) {

    public RectificacionDatosRequest {
        email = EmailNormalizer.normalizar(email);
    }

    @AssertTrue(message = "Indicá al menos un dato a rectificar (nombreCompleto, telefono, email o dni).")
    public boolean isAlgunDatoInformado() {
        return nombreCompleto != null || telefono != null || email != null || dni != null;
    }

    @Override
    public String toString() {
        return "RectificacionDatosRequest[nombreCompleto=" + (nombreCompleto != null ? "***" : null)
                + ", telefono=" + (telefono != null ? "***" : null) + ", email=" + (email != null ? "***" : null)
                + ", dni=" + (dni != null ? "***" : null) + ", passwordActual=" + (passwordActual != null ? "***" : null)
                + "]";
    }
}
