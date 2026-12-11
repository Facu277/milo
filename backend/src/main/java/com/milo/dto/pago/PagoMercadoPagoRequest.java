package com.milo.dto.pago;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Pago simulado con Mercado Pago (docs/03 §1). */
public record PagoMercadoPagoRequest(
        @NotNull(message = "El turno es obligatorio.")
        UUID turnoId,

        @NotNull(message = "El resultado es obligatorio (APROBADO o RECHAZADO).")
        ResultadoPagoSimulado resultado) {
}
