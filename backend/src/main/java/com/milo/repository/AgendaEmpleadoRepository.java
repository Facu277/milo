package com.milo.repository;

import com.milo.domain.entity.AgendaEmpleado;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Franjas de agenda. Todas las consultas filtran por {@code negocioId} (la tabla lo lleva
 * para filtrar por tenant sin JOIN).
 */
public interface AgendaEmpleadoRepository extends JpaRepository<AgendaEmpleado, UUID> {

    Optional<AgendaEmpleado> findByIdAndNegocioId(UUID id, UUID negocioId);

    @Query("select a from AgendaEmpleado a join fetch a.empleado left join fetch a.servicio "
            + "where a.negocio.id = :negocioId and a.empleado.id = :empleadoId "
            + "order by a.diaSemana, a.horaInicio")
    List<AgendaEmpleado> findDeEmpleado(@Param("negocioId") UUID negocioId, @Param("empleadoId") UUID empleadoId);

    @Query("select a from AgendaEmpleado a join fetch a.empleado e left join fetch a.servicio "
            + "where a.negocio.id = :negocioId order by e.nombreCompleto, a.diaSemana, a.horaInicio")
    List<AgendaEmpleado> findDeNegocio(@Param("negocioId") UUID negocioId);

    /** Franjas del mismo empleado y día (control de solapamiento). */
    List<AgendaEmpleado> findByNegocioIdAndEmpleadoIdAndDiaSemana(UUID negocioId, UUID empleadoId, Integer diaSemana);

    /**
     * Franjas aplicables a un servicio en un día: las atadas al servicio y las genéricas
     * ({@code servicio_id IS NULL} = todos los servicios del empleado).
     */
    @Query("select a from AgendaEmpleado a "
            + "where a.negocio.id = :negocioId and a.empleado.id in :empleadoIds and a.diaSemana = :diaSemana "
            + "and (a.servicio is null or a.servicio.id = :servicioId) "
            + "order by a.horaInicio")
    List<AgendaEmpleado> findAplicables(@Param("negocioId") UUID negocioId,
            @Param("empleadoIds") Collection<UUID> empleadoIds,
            @Param("servicioId") UUID servicioId,
            @Param("diaSemana") Integer diaSemana);

    /** Al quitar la habilitación empleado ↔ servicio se eliminan las franjas atadas a ese par. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from AgendaEmpleado a "
            + "where a.negocio.id = :negocioId and a.empleado.id = :empleadoId and a.servicio.id = :servicioId")
    int eliminarDeEmpleadoYServicio(@Param("negocioId") UUID negocioId,
            @Param("empleadoId") UUID empleadoId,
            @Param("servicioId") UUID servicioId);
}
