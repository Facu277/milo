package com.milo.dto.turno;

import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Turno para cualquier vista (cliente, empleado, admin). Nunca incluye datos de contacto del
 * cliente (la cartera del ADMIN los expone aparte); un cliente anonimizado se muestra como
 * "Usuario Anonimizado". Para el personal del negocio (ADMIN / EMPLEADO), en un checkout que
 * nunca se pagó ({@code PENDIENTE_PAGO}, o {@code CANCELADO} sin {@code metodoPago})
 * {@code clienteNombre} llega enmascarado (inicial + "***") y {@code clienteId} en {@code null}
 * (ver {@code TurnoMapper.Vista}).
 *
 * @param esperandoDecisionCliente cancelado por imprevisto del prestador: el cliente debe elegir
 *                                 reprogramar sin cargo o cancelar con reembolso del 100 %
 * @param reprogramable            el cliente puede reprogramarlo ahora (CONFIRMADO y faltan
 *                                 {@code >= 48 hs}, o esperando su decisión tras una emergencia)
 * @param cancelable               el cliente puede cancelarlo ahora
 */
public record TurnoResponse(
        UUID id,
        String codigoReserva,
        UUID negocioId,
        String negocioNombre,
        UUID servicioId,
        String servicioNombre,
        UUID empleadoId,
        String empleadoNombre,
        UUID clienteId,
        String clienteNombre,
        LocalDate fecha,
        LocalTime horaInicio,
        LocalTime horaFin,
        String lugar,
        EstadoTurno estado,
        BigDecimal montoArs,
        MetodoPago metodoPago,
        String comprobanteUrl,
        OffsetDateTime bloqueoExpiraEn,
        String motivoCancelacion,
        CanceladoPor canceladoPor,
        boolean reembolsado,
        boolean esperandoDecisionCliente,
        boolean reprogramable,
        boolean cancelable,
        OffsetDateTime createdAt) {
}
