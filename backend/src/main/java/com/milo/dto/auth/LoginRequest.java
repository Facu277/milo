package com.milo.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "El email es obligatorio.")
        @Email(message = "El email no tiene un formato válido.")
        @Size(max = 255, message = "El email no puede superar los 255 caracteres.")
        String email,

        @NotBlank(message = "La contraseña es obligatoria.")
        @Size(max = 72, message = "La contraseña no puede superar los 72 caracteres.")
        String password) {

    /** Normaliza el email (trim + minúsculas) antes de que se valide. */
    public LoginRequest {
        email = EmailNormalizer.normalizar(email);
    }

    /** Sin datos personales ni secretos (Ley 25.326): puede terminar en logs o mensajes de error. */
    @Override
    public String toString() {
        return "LoginRequest[email=" + (email != null ? "***" : null) + ", password=***]";
    }
}
