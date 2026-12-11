package com.milo.dto.pago;

import com.milo.dto.turno.TurnoResponse;

/**
 * Resultado del pago simulado. {@code RECHAZADO} no es un error: el turno sigue en
 * {@code PENDIENTE_PAGO} y se puede reintentar mientras el bloqueo esté vigente.
 */
public record PagoResponse(
        ResultadoPagoSimulado resultado,
        String mensaje,
        TurnoResponse turno) {
}
