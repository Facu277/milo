package com.milo.repository;

import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.RolSistema;
import com.milo.repository.projection.ConteoPorNegocio;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * ADMIN/EMPLEADO de los negocios. Las búsquedas operativas filtran SIEMPRE por
 * {@code negocioId}; la búsqueda por email solo se usa en el login y en el control de
 * unicidad (global por diseño: el email es único y en el login todavía no se conoce el tenant).
 *
 * <p>Las búsquedas por email reciben el email YA normalizado y comparan contra
 * {@code lower(email)} para usar el índice {@code uk_usuarios_negocio_email_lower} (V4).
 */
public interface UsuarioNegocioRepository extends JpaRepository<UsuarioNegocio, UUID> {

    /** Login: trae el negocio en la misma consulta para validar su estado. */
    @Query("select u from UsuarioNegocio u join fetch u.negocio where lower(u.email) = :email")
    Optional<UsuarioNegocio> findByEmailNormalizado(@Param("email") String emailNormalizado);

    @Query("select case when count(u) > 0 then true else false end from UsuarioNegocio u "
            + "where lower(u.email) = :email")
    boolean existsByEmailNormalizado(@Param("email") String emailNormalizado);

    /** Usuario dentro de su tenant, con el negocio cargado (validación de sesión y perfil). */
    @EntityGraph(attributePaths = "negocio")
    Optional<UsuarioNegocio> findConNegocioByIdAndNegocioId(UUID id, UUID negocioId);

    // ------------------------------------------------------------------
    // Operativas (siempre por tenant)
    // ------------------------------------------------------------------

    Optional<UsuarioNegocio> findByIdAndNegocioId(UUID id, UUID negocioId);

    List<UsuarioNegocio> findByNegocioIdOrderByNombreCompletoAsc(UUID negocioId);

    long countByNegocioIdAndRolAndActivoTrue(UUID negocioId, RolSistema rol);

    /**
     * Prestadores activos de un servicio dentro de un negocio (habilitados en
     * {@code empleado_servicio}). Se usa en el portal público y en la disponibilidad.
     */
    @Query("select u from EmpleadoServicio es join es.empleado u "
            + "where es.negocio.id = :negocioId and es.servicio.id = :servicioId and u.activo = true "
            + "order by u.nombreCompleto")
    List<UsuarioNegocio> findPrestadoresActivos(@Param("negocioId") UUID negocioId,
            @Param("servicioId") UUID servicioId);

    // ------------------------------------------------------------------
    // Métricas del Owner (agregadas, sin datos personales)
    // ------------------------------------------------------------------

    long countByActivoTrue();

    @Query("select u.negocio.id as negocioId, count(u) as total from UsuarioNegocio u "
            + "where u.negocio.id in :negocioIds group by u.negocio.id")
    List<ConteoPorNegocio> contarPorNegocio(@Param("negocioIds") Collection<UUID> negocioIds);
}
