package com.milo.dto.notificacion;

import com.milo.domain.enums.TipoNotificacion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Email simulado de la bandeja del MVP. */
public record NotificacionResponse(
        UUID id,
        UUID negocioId,
        String negocioNombre,
        UUID turnoId,
        String codigoReserva,
        String destinatarioEmail,
        TipoNotificacion tipoEvento,
        String asunto,
        String cuerpoHtml,
        List<AccionNotificacion> acciones,
        OffsetDateTime enviadoAt) {
}
