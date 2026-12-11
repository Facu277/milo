package com.milo.repository;

import com.milo.domain.entity.Servicio;
import com.milo.repository.projection.ConteoPorNegocio;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Servicios. Toda búsqueda operativa filtra por {@code negocioId}: un servicio de otro
 * negocio se comporta como inexistente (404).
 */
public interface ServicioRepository extends JpaRepository<Servicio, UUID> {

    Optional<Servicio> findByIdAndNegocioId(UUID id, UUID negocioId);

    Optional<Servicio> findByIdAndNegocioIdAndActivoTrue(UUID id, UUID negocioId);

    List<Servicio> findByNegocioIdOrderByNombreAsc(UUID negocioId);

    List<Servicio> findByNegocioIdAndActivoOrderByNombreAsc(UUID negocioId, boolean activo);

    /** Servicios activos sin duración: impiden pasar el negocio a duración fija por Admin. */
    List<Servicio> findByNegocioIdAndActivoTrueAndDuracionMinutosIsNullOrderByNombreAsc(UUID negocioId);

    @Query("select s.negocio.id as negocioId, count(s) as total from Servicio s "
            + "where s.negocio.id in :negocioIds group by s.negocio.id")
    List<ConteoPorNegocio> contarPorNegocio(@Param("negocioIds") Collection<UUID> negocioIds);

    @Query("select s.negocio.id as negocioId, count(s) as total from Servicio s "
            + "where s.negocio.id in :negocioIds and s.activo = true group by s.negocio.id")
    List<ConteoPorNegocio> contarActivosPorNegocio(@Param("negocioIds") Collection<UUID> negocioIds);
}
