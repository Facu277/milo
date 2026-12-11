package com.milo.dto.privacidad;

import java.time.OffsetDateTime;

/**
 * Comprobante de la supresión ejecutada. No incluye ningún dato personal (ya no existen).
 *
 * @param turnosConservados        turnos conservados como registro contable disociado
 * @param checkoutsCancelados      checkouts {@code PENDIENTE_PAGO} (sin pago) cancelados
 * @param notificacionesDisociadas emails simulados con destinatario y cuerpo reemplazados
 * @param vinculosConservados      vínculos con negocios conservados (notas internas borradas)
 */
public record SupresionDatosResponse(
        OffsetDateTime suprimidoEn,
        long turnosConservados,
        int checkoutsCancelados,
        int notificacionesDisociadas,
        int vinculosConservados,
        String mensaje) {
}
