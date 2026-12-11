package com.milo.service;

import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.EstadoTurno;
import com.milo.dto.turno.TurnoResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Conversión {@link Turno} → {@link TurnoResponse} (requiere las asociaciones accesibles). */
public final class TurnoMapper {

    /** Sufijo del nombre enmascarado: "Juan Pérez" → "J***". */
    public static final String SUFIJO_ENMASCARADO = "***";

    /**
     * Quién consume la respuesta. Decide si los datos del cliente de un checkout no pagado se
     * enmascaran.
     *
     * <ul>
     *   <li>{@link #TITULAR}: el propio cliente (Mis Turnos, pago, exportación ARCO). Ve sus
     *       datos completos en cualquier estado.</li>
     *   <li>{@link #NEGOCIO}: personal del negocio (ADMIN / EMPLEADO). En un checkout que nunca
     *       se pagó ({@code PENDIENTE_PAGO}, o {@code CANCELADO} sin {@code metodoPago}: expirado,
     *       abandonado por el cliente o cancelado por el ADMIN antes del pago) el nombre se reduce a
     *       inicial + {@value #SUFIJO_ENMASCARADO} y {@code clienteId} va en {@code null}.</li>
     * </ul>
     *
     * <p><b>Decisión (Ley 25.326 arts. 4 y 10, finalidad):</b> un checkout {@code PENDIENTE_PAGO}
     * es un intento de reserva que todavía no generó relación con el comercio (el vínculo en
     * {@code cliente_negocio} recién nace al confirmarse el pago). El negocio solo necesita saber
     * que el horario está retenido; la identidad del cliente se le revela al acreditarse el pago.
     * {@code clienteId} también se oculta porque permitiría correlacionar al cliente con su
     * cartera o con otros checkouts. El {@link TurnoResponse} nunca lleva email ni teléfono.
     * El enmascarado se mantiene cuando el checkout termina {@code CANCELADO} sin pago: si no,
     * bastaría esperar la expiración de 10 min para leer el nombre en la agenda. Invariante en
     * que se apoya: {@code metodoPago} solo se completa al acreditarse el pago o en el alta manual
     * confirmada del ADMIN (ver {@code TurnoRepository}).
     */
    public enum Vista {
        TITULAR,
        NEGOCIO
    }

    private TurnoMapper() {
    }

    /**
     * @param ahora                  instante actual (Clock) para calcular las banderas
     * @param politicaReprogramacion anticipación mínima para reprogramar sin costo (48 hs)
     * @param vista                  consumidor de la respuesta (ver {@link Vista})
     */
    public static TurnoResponse aResponse(Turno t, Instant ahora, Duration politicaReprogramacion, Vista vista) {
        Cliente c = t.getCliente();
        boolean esperando = ReglasTurno.esperandoDecisionCliente(t);
        boolean confirmado = t.getEstado() == EstadoTurno.CONFIRMADO;
        boolean reprogramable = confirmado
                && (esperando || ReglasTurno.cumpleAnticipacion(t, ahora, politicaReprogramacion));
        boolean cancelable = confirmado || t.getEstado() == EstadoTurno.PENDIENTE_PAGO;
        boolean enmascarar = debeEnmascararCliente(t, vista);
        UUID clienteId = enmascarar ? null : c.getId();
        String clienteNombre;
        if (c.isAnonimizado()) {
            clienteNombre = CarteraClienteService.NOMBRE_ANONIMIZADO;
        } else if (enmascarar) {
            clienteNombre = enmascararNombre(c.getNombreCompleto());
        } else {
            clienteNombre = c.getNombreCompleto();
        }
        return new TurnoResponse(
                t.getId(),
                t.getCodigoReserva(),
                t.getNegocio().getId(),
                t.getNegocio().getNombre(),
                t.getServicio().getId(),
                t.getServicio().getNombre(),
                t.getEmpleado().getId(),
                t.getEmpleado().getNombreCompleto(),
                clienteId,
                clienteNombre,
                t.getFecha(),
                t.getHoraInicio(),
                t.getHoraFin(),
                t.getLugar(),
                t.getEstado(),
                t.getMontoArs(),
                t.getMetodoPago(),
                t.getComprobanteUrl(),
                t.getBloqueoExpiraEn(),
                t.getMotivoCancelacion(),
                t.getCanceladoPor(),
                t.isReembolsado(),
                esperando,
                reprogramable,
                cancelable,
                t.getCreatedAt());
    }

    /** El personal del negocio no ve la identidad del cliente en un checkout sin pagar. */
    static boolean debeEnmascararCliente(Turno t, Vista vista) {
        return vista == Vista.NEGOCIO && checkoutSinPago(t);
    }

    /** {@code PENDIENTE_PAGO}, o {@code CANCELADO} sin pago acreditado ({@code metodoPago} nulo). */
    static boolean checkoutSinPago(Turno t) {
        return t.getEstado() == EstadoTurno.PENDIENTE_PAGO
                || (t.getEstado() == EstadoTurno.CANCELADO && t.getMetodoPago() == null);
    }

    /**
     * Inicial (en mayúscula) + {@value #SUFIJO_ENMASCARADO}; sin nombre utilizable, solo el
     * sufijo. Trabaja por code point para no partir letras fuera del plano básico.
     */
    static String enmascararNombre(String nombreCompleto) {
        String limpio = Textos.limpiar(nombreCompleto);
        if (limpio == null) {
            return SUFIJO_ENMASCARADO;
        }
        String inicial = new String(Character.toChars(limpio.codePointAt(0))).toUpperCase(Locale.ROOT);
        return inicial + SUFIJO_ENMASCARADO;
    }
}
