package com.milo.service;

import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.EstadoTurno;
import com.milo.dto.turno.TurnoResponse;
import java.time.Duration;
import java.time.Instant;

/** Conversión {@link Turno} → {@link TurnoResponse} (requiere las asociaciones accesibles). */
public final class TurnoMapper {

    private TurnoMapper() {
    }

    /**
     * @param ahora                  instante actual (Clock) para calcular las banderas
     * @param politicaReprogramacion anticipación mínima para reprogramar sin costo (48 hs)
     */
    public static TurnoResponse aResponse(Turno t, Instant ahora, Duration politicaReprogramacion) {
        Cliente c = t.getCliente();
        boolean esperando = ReglasTurno.esperandoDecisionCliente(t);
        boolean confirmado = t.getEstado() == EstadoTurno.CONFIRMADO;
        boolean reprogramable = confirmado
                && (esperando || ReglasTurno.cumpleAnticipacion(t, ahora, politicaReprogramacion));
        boolean cancelable = confirmado || t.getEstado() == EstadoTurno.PENDIENTE_PAGO;
        return new TurnoResponse(
                t.getId(),
                t.getCodigoReserva(),
                t.getNegocio().getId(),
                t.getNegocio().getNombre(),
                t.getServicio().getId(),
                t.getServicio().getNombre(),
                t.getEmpleado().getId(),
                t.getEmpleado().getNombreCompleto(),
                c.getId(),
                c.isAnonimizado() ? CarteraClienteService.NOMBRE_ANONIMIZADO : c.getNombreCompleto(),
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
}
