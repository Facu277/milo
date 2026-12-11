package com.milo.dto.owner;

import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.EstadoTurno;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Fila del listado de negocios del OWNER: estado y conteos de actividad.
 *
 * @param cantidadEmpleadosDeclarada valor configurado por el negocio ({@code cantidad_empleados})
 * @param usuariosRegistrados        usuarios de negocio (ADMIN + EMPLEADO) dados de alta
 * @param turnosPorEstado            todos los estados presentes, con 0 si no hay turnos
 */
public record NegocioResumenOwnerResponse(
        UUID id,
        String nombre,
        String rubro,
        EstadoNegocio estado,
        String motivoSuspension,
        OffsetDateTime createdAt,
        int cantidadEmpleadosDeclarada,
        long usuariosRegistrados,
        long serviciosActivos,
        long serviciosTotales,
        long turnosTotales,
        Map<EstadoTurno, Long> turnosPorEstado) {
}
