package com.milo.dto.negocio;

import com.milo.dto.auth.EmailNormalizer;
import com.milo.dto.comun.Patrones;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Configuración del negocio por su ADMIN ({@code PUT}: reemplaza todos los campos editables;
 * los opcionales enviados vacíos o nulos se borran). Nombre, rubro, estado y consentimiento
 * no se editan por esta vía.
 */
public record ActualizarNegocioRequest(
        @Size(max = 2000, message = "La descripción no puede superar los 2000 caracteres.")
        String descripcion,

        @NotBlank(message = "La dirección del local es obligatoria (la atención es 100 % presencial).")
        @Size(max = 255, message = "La dirección no puede superar los 255 caracteres.")
        String direccionLocal,

        @Pattern(regexp = Patrones.TELEFONO_OPCIONAL, message = Patrones.MSG_TELEFONO)
        String telefono,

        @Email(message = "El email del negocio no tiene un formato válido.")
        @Size(max = 255, message = "El email del negocio no puede superar los 255 caracteres.")
        String email,

        @NotNull(message = "La cantidad de empleados es obligatoria.")
        @Min(value = 1, message = "La cantidad de empleados debe ser al menos 1.")
        @Max(value = 1000, message = "La cantidad de empleados no puede superar 1000.")
        Integer cantidadEmpleados,

        @Pattern(regexp = Patrones.CBU_OPCIONAL, message = Patrones.MSG_CBU)
        String cbu,

        @Size(max = 100, message = "El alias no puede superar los 100 caracteres.")
        String cbuAlias,

        @Size(max = 255, message = "La clave pública de Mercado Pago no puede superar los 255 caracteres.")
        String mpPublicKey,

        @NotNull(message = "Indicá si la duración la define el Admin (true) o cada Empleado (false).")
        Boolean duracionDefinidaPorAdmin) {

    public ActualizarNegocioRequest {
        email = EmailNormalizer.normalizar(email);
    }
}
