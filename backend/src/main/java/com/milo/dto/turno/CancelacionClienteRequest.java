package com.milo.dto.turno;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Cancelación definitiva por el cliente. Refleja el modal de advertencia (docs/03 §2): exige
 * aceptar expresamente que no se devuelve el dinero abonado.
 */
public record CancelacionClienteRequest(
        @NotNull(message = "Debés confirmar que entendés que no se devuelve el dinero abonado.")
        @AssertTrue(message = "Debés confirmar que entendés que no se devuelve el dinero abonado.")
        Boolean aceptoNoReembolso) {
}
