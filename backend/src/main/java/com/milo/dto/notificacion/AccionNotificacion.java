package com.milo.dto.notificacion;

import java.util.UUID;

/**
 * Botón de un email simulado (se persiste en {@code notificaciones_simuladas.acciones_json}).
 *
 * @param tipo        acción estable para el frontend (p. ej. {@code REPROGRAMAR_TURNO})
 * @param etiqueta    texto del botón
 * @param ruta        ruta del frontend a la que redirige
 * @param metodoHttp  método del endpoint de la API que ejecuta la acción ({@code null} si solo navega)
 * @param endpoint    endpoint de la API ({@code null} si solo navega)
 * @param advertencia texto a destacar antes de confirmar ({@code null} si no aplica)
 */
public record AccionNotificacion(
        String tipo,
        String etiqueta,
        UUID turnoId,
        String ruta,
        String metodoHttp,
        String endpoint,
        String advertencia) {

    public static final String VER_TURNO = "VER_TURNO";
    public static final String REPROGRAMAR_TURNO = "REPROGRAMAR_TURNO";
    public static final String CANCELAR_TURNO = "CANCELAR_TURNO";
    public static final String REPROGRAMAR_SIN_CARGO = "REPROGRAMAR_SIN_CARGO";
    public static final String CANCELAR_CON_REEMBOLSO = "CANCELAR_CON_REEMBOLSO";
}
