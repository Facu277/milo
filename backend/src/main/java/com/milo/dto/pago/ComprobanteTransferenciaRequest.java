package com.milo.dto.pago;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Metadatos del comprobante de transferencia simulado (variante JSON del endpoint; también se
 * acepta {@code multipart/form-data} con el archivo, del que solo se guarda el nombre).
 */
public record ComprobanteTransferenciaRequest(
        @NotNull(message = "El turno es obligatorio.")
        UUID turnoId,

        @NotBlank(message = "El nombre del archivo del comprobante es obligatorio.")
        @Size(max = 200, message = "El nombre del archivo no puede superar los 200 caracteres.")
        @Pattern(regexp = "(?i)^.+\\.(pdf|jpg|jpeg|png)$",
                message = "El comprobante debe ser un archivo .pdf, .jpg, .jpeg o .png.")
        String nombreArchivo,

        @Size(max = 100, message = "El tipo de contenido no puede superar los 100 caracteres.")
        String tipoContenido) {
}
