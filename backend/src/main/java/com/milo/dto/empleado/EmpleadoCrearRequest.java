package com.milo.dto.empleado;

import com.milo.domain.enums.RolSistema;
import com.milo.dto.auth.EmailNormalizer;
import com.milo.dto.comun.Patrones;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Alta de un usuario del negocio por su ADMIN. {@code rol} solo admite ADMIN o EMPLEADO
 * (se valida en EmpleadoService). El email es único entre todas las cuentas de Milo.
 */
public record EmpleadoCrearRequest(
        @NotBlank(message = "El nombre completo es obligatorio.")
        @Size(max = 150, message = "El nombre completo no puede superar los 150 caracteres.")
        String nombreCompleto,

        @NotBlank(message = "El email es obligatorio.")
        @Email(message = "El email no tiene un formato válido.")
        @Size(max = 255, message = "El email no puede superar los 255 caracteres.")
        String email,

        @Pattern(regexp = Patrones.TELEFONO_OPCIONAL, message = Patrones.MSG_TELEFONO)
        String telefono,

        @NotBlank(message = "La contraseña es obligatoria.")
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres.")
        String password,

        @NotNull(message = "El rol es obligatorio (ADMIN o EMPLEADO).")
        RolSistema rol,

        @Size(max = 150, message = "La especialización no puede superar los 150 caracteres.")
        String especializacion) {

    public EmpleadoCrearRequest {
        email = EmailNormalizer.normalizar(email);
    }

    /** Sin datos personales ni secretos (Ley 25.326): puede terminar en logs o mensajes de error. */
    @Override
    public String toString() {
        return "EmpleadoCrearRequest[nombreCompleto=" + (nombreCompleto != null ? "***" : null)
                + ", email=" + (email != null ? "***" : null) + ", telefono=" + (telefono != null ? "***" : null)
                + ", rol=" + rol + ", especializacion=" + especializacion + ", password=***]";
    }
}
