package com.milo.dto.turno;

/**
 * Cancelación definitiva por el cliente. Refleja el modal de advertencia (docs/03 §2): exige
 * aceptar expresamente que no se devuelve el dinero abonado.
 *
 * <p>La obligatoriedad de {@code aceptoNoReembolso = true} se valida en
 * {@code CancelacionService} y no con Bean Validation, porque depende del estado del turno: si
 * el turno espera la decisión del cliente tras una emergencia del negocio, la cancelación
 * reembolsa el 100 % y no hay pérdida que aceptar (el cuerpo puede omitirse).
 */
public record CancelacionClienteRequest(Boolean aceptoNoReembolso) {
}
