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
 *                           con las notas internas que cada comercio registró sobre el titular
 * @param turnos             turnos en todos los negocios, más recientes primero
 * @param notificaciones     emails simulados recibidos, más recientes primero
 * @param aclaraciones       qué se excluye o cómo interpretar los datos, y por qué
 */
public record ExportacionDatosResponse(
        OffsetDateTime generadoEn,
        String marcoLegal,
        DatosPersonalesResponse titular,
        List<VinculoNegocio> negociosVinculados,
        List<TurnoResponse> turnos,
        List<NotificacionResponse> notificaciones,
        List<String> aclaraciones) {

    /**
     * Negocio con el que el cliente tiene vínculo, fecha del primer turno confirmado allí y las
     * notas internas que ese negocio registró sobre el titular.
     *
     * @param notasInternas {@code cliente_negocio.notas_internas} tal como las guardó el negocio;
     *                      {@code null} si no hay notas (la clave se incluye siempre en el JSON,
     *                      para que la estructura de la exportación sea estable)
     */
    public record VinculoNegocio(UUID negocioId, String negocioNombre, OffsetDateTime primerTurnoAt,
            String notasInternas) {

        /** Sin el texto de las notas: puede contener datos personales y no debe llegar a los logs. */
        @Override
        public String toString() {
            return "VinculoNegocio[negocioId=" + negocioId + ", negocioNombre=" + negocioNombre + ", primerTurnoAt="
                    + primerTurnoAt + ", notasInternas=" + (notasInternas != null ? "***" : null) + "]";
        }
    }

    @Override
    public String toString() {
        return "ExportacionDatosResponse[titular=" + titular + ", turnos=" + (turnos != null ? turnos.size() : 0)
                + ", notificaciones=" + (notificaciones != null ? notificaciones.size() : 0) + "]";
    }
}
