package com.milo.dto.pago;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Datos para pagar por transferencia un turno {@code PENDIENTE_PAGO} con bloqueo vigente
 * (docs/03 §1.2). Solo lo recibe el CLIENTE titular del turno: el portal público no expone
 * CBU ni alias, porque el CBU de un titular persona física puede ser un dato personal
 * (Ley 25.326).
 *
 * @param cbu             CBU de 22 dígitos del negocio, o {@code null} si solo informó alias
 * @param cbuAlias        alias de transferencia, o {@code null} si solo informó CBU
 * @param montoArs        importe exacto a transferir (el del turno)
 * @param codigoReserva   referencia sugerida para el concepto de la transferencia
 * @param bloqueoExpiraEn límite para subir el comprobante; después el horario se libera
 */
public record DatosTransferenciaResponse(
        UUID turnoId,
        String codigoReserva,
        String negocioNombre,
        String cbu,
        String cbuAlias,
        BigDecimal montoArs,
        OffsetDateTime bloqueoExpiraEn) {
}
