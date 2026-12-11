package com.milo.dto.servicio;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Alta / edición de un servicio por el ADMIN. {@code duracionMinutos} es obligatoria si el
 * negocio tiene {@code duracionDefinidaPorAdmin = true} (se valida en ServicioService).
 */
public record ServicioRequest(
        @NotBlank(message = "El nombre del servicio es obligatorio.")
        @Size(max = 150, message = "El nombre no puede superar los 150 caracteres.")
        String nombre,

        @Size(max = 2000, message = "La descripción no puede superar los 2000 caracteres.")
        String descripcion,

        @Size(max = 150, message = "La especialización no puede superar los 150 caracteres.")
        String especializacion,

        @NotNull(message = "El monto en ARS es obligatorio.")
        @Positive(message = "El monto en ARS debe ser mayor a 0.")
        @Digits(integer = 10, fraction = 2, message = "El monto admite hasta 10 enteros y 2 decimales.")
        BigDecimal montoArs,

        @Positive(message = "La duración debe ser mayor a 0 minutos.")
        @Max(value = 720, message = "La duración no puede superar los 720 minutos.")
        Integer duracionMinutos) {
}
