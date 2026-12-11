package com.milo.service;

/**
 * Canal de salida de las notificaciones (docs/03 §3.4). En el MVP la única implementación es
 * {@link BandejaSimuladaNotificacionProvider}, que persiste el email en
 * {@code notificaciones_simuladas}; en Fase 2 se suma WhatsApp Business API sin tocar a
 * NotificacionSimuladaService, que solo arma el contenido.
 */
public interface NotificacionProvider {

    /**
     * Entrega (o registra) el mensaje. Debe hacer visibles de inmediato las violaciones de
     * integridad (p. ej. el recordatorio único por turno) para que el llamador las traduzca.
     */
    void enviar(MensajeNotificacion mensaje);
}
