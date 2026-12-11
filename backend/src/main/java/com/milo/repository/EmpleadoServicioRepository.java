package com.milo.repository;

import com.milo.domain.entity.EmpleadoServicio;
import com.milo.domain.entity.EmpleadoServicioId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Habilitaciones empleado ↔ servicio. Todas las consultas filtran por {@code negocioId}.
 */
public interface EmpleadoServicioRepository extends JpaRepository<EmpleadoServicio, EmpleadoServicioId> {

    @Query("select case when count(es) > 0 then true else false end from EmpleadoServicio es "
            + "where es.negocio.id = :negocioId and es.empleado.id = :empleadoId and es.servicio.id = :servicioId")
    boolean existeHabilitacion(@Param("negocioId") UUID negocioId,
            @Param("empleadoId") UUID empleadoId,
            @Param("servicioId") UUID servicioId);

    @Query("select es from EmpleadoServicio es "
            + "where es.negocio.id = :negocioId and es.empleado.id = :empleadoId and es.servicio.id = :servicioId")
    Optional<EmpleadoServicio> buscarHabilitacion(@Param("negocioId") UUID negocioId,
            @Param("empleadoId") UUID empleadoId,
            @Param("servicioId") UUID servicioId);

    /** Servicios habilitados de un empleado (con el servicio cargado). */
    @Query("select es from EmpleadoServicio es join fetch es.servicio s "
            + "where es.negocio.id = :negocioId and es.empleado.id = :empleadoId order by s.nombre")
    List<EmpleadoServicio> findConServicioDeEmpleado(@Param("negocioId") UUID negocioId,
            @Param("empleadoId") UUID empleadoId);

    /** Todas las habilitaciones del negocio (listado de empleados sin N+1). */
    @Query("select es from EmpleadoServicio es join fetch es.servicio s "
            + "where es.negocio.id = :negocioId order by s.nombre")
    List<EmpleadoServicio> findConServicioDeNegocio(@Param("negocioId") UUID negocioId);
}
