package com.milo.dto.empleado;

import com.milo.domain.enums.RolSistema;
import com.milo.dto.comun.Patrones;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Edición de un usuario del negocio por su ADMIN. El email y la contraseña no se editan acá. */
public record EmpleadoActualizarRequest(
        @NotBlank(message = "El nombre completo es obligatorio.")
        @Size(max = 150, message = "El nombre completo no puede superar los 150 caracteres.")
        String nombreCompleto,

        @Pattern(regexp = Patrones.TELEFONO_OPCIONAL, message = Patrones.MSG_TELEFONO)
        String telefono,

        @NotNull(message = "El rol es obligatorio (ADMIN o EMPLEADO).")
        RolSistema rol,

        @Size(max = 150, message = "La especialización no puede superar los 150 caracteres.")
        String especializacion) {
}
