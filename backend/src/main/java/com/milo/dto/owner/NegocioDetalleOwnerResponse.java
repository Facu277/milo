package com.milo.dto.owner;

import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.RolSistema;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Detalle de un negocio para el OWNER: datos, empleados, servicios y volumen de actividad.
 * No expone CBU ni clave de Mercado Pago (solo si el cobro está configurado) ni datos de
 * clientes (la cartera es exclusiva del negocio, Ley 25.326 arts. 4 y 10).
 */
public record NegocioDetalleOwnerResponse(
        UUID id,
        String nombre,
        String rubro,
        String descripcion,
        String direccionLocal,
        String telefono,
        String email,
        EstadoNegocio estado,
        String motivoSuspension,
        int cantidadEmpleados,
        boolean duracionDefinidaPorAdmin,
        boolean cobroConfigurado,
        OffsetDateTime fechaConsentimiento,
        OffsetDateTime createdAt,
        List<EmpleadoItem> empleados,
        List<ServicioItem> servicios,
        Volumen volumen) {

    public record EmpleadoItem(
            UUID id,
            String nombreCompleto,
            String email,
            RolSistema rol,
            String especializacion,
            boolean activo) {
    }

    public record ServicioItem(
            UUID id,
            String nombre,
            String especializacion,
            BigDecimal montoArs,
            Integer duracionMinutos,
            boolean activo) {
    }

    /**
     * @param facturacionBrutaArs turnos pagados no reembolsados (ver {@code TurnoRepository#FACTURABLE})
     * @param clientesEnCartera   cantidad de clientes vinculados (solo el número)
     */
    public record Volumen(
            Map<EstadoTurno, Long> turnosPorEstado,
            long turnosTotales,
            BigDecimal facturacionBrutaArs,
            long clientesEnCartera) {
    }
}
