package com.milo.dto.privacidad;

import com.milo.dto.notificacion.NotificacionResponse;
import com.milo.dto.turno.TurnoResponse;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Derecho de acceso (Ley 25.326 art. 14): todos los datos personales del cliente que Milo
 * trata, en JSON estructurado.
 *
 * @param titular            datos de la cuenta (sin {@code passwordHash})
 * @param negociosVinculados negocios en cuya cartera figura (vínculo {@code cliente_negocio}),
 *                           sin las notas internas del comercio (ver {@code aclaraciones})
 * @param turnos             turnos en todos los negocios, más recientes primero
 * @param notificaciones     emails simulados recibidos, más recientes primero
 * @param aclaraciones       qué se excluye y por qué
 */
public record ExportacionDatosResponse(
        OffsetDateTime generadoEn,
        String marcoLegal,
        DatosPersonalesResponse titular,
        List<VinculoNegocio> negociosVinculados,
        List<TurnoResponse> turnos,
        List<NotificacionResponse> notificaciones,
        List<String> aclaraciones) {

    /** Negocio con el que el cliente tiene vínculo y fecha del primer turno confirmado allí. */
    public record VinculoNegocio(UUID negocioId, String negocioNombre, OffsetDateTime primerTurnoAt) {
    }

    @Override
    public String toString() {
        return "ExportacionDatosResponse[titular=" + titular + ", turnos=" + (turnos != null ? turnos.size() : 0)
                + ", notificaciones=" + (notificaciones != null ? notificaciones.size() : 0) + "]";
    }
}
