package com.milo.dto.notificacion;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Resultado de una pasada del recordatorio de 48 hs (scheduler o disparo manual).
 *
 * @param ventanaDesde      inicio exclusivo de la ventana ({@code now + 48 h}); {@code null} si
 *                          se disparó para un turno puntual
 * @param ventanaHasta      fin inclusivo ({@code now + 49 h}); {@code null} para un turno puntual
 * @param candidatos        turnos CONFIRMADO evaluados
 * @param enviados          recordatorios generados
 * @param omitidos          turnos que ya tenían su recordatorio (control previo o índice único)
 * @param turnosNotificados ids de los turnos a los que se envió el recordatorio
 */
public record RecordatorioSimulacionResponse(
        OffsetDateTime ventanaDesde,
        OffsetDateTime ventanaHasta,
        int candidatos,
        int enviados,
        int omitidos,
        List<UUID> turnosNotificados) {
}
