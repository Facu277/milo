package com.milo.service;

import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.TipoNotificacion;
import com.milo.dto.notificacion.AccionNotificacion;
import java.util.List;
import java.util.Objects;

/**
 * Mensaje listo para entregar por un {@link NotificacionProvider}. {@code cuerpoHtml} ya viene
 * con los datos dinámicos escapados.
 */
public record MensajeNotificacion(
        Negocio negocio,
        Turno turno,
        String destinatarioEmail,
        TipoNotificacion tipo,
        String asunto,
        String cuerpoHtml,
        List<AccionNotificacion> acciones) {

    public MensajeNotificacion {
        Objects.requireNonNull(negocio, "negocio");
        Objects.requireNonNull(destinatarioEmail, "destinatarioEmail");
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(asunto, "asunto");
        Objects.requireNonNull(cuerpoHtml, "cuerpoHtml");
        acciones = acciones == null ? List.of() : List.copyOf(acciones);
    }
}
