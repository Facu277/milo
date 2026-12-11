package com.milo.repository;

import com.milo.domain.entity.Negocio;
import com.milo.domain.enums.EstadoNegocio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Negocios (entidad raíz multi-tenant). El listado completo solo lo usa el OWNER; el
 * portal público filtra siempre por {@link EstadoNegocio#HABILITADO}.
 */
public interface NegocioRepository extends JpaRepository<Negocio, UUID> {

    Optional<Negocio> findByIdAndEstado(UUID id, EstadoNegocio estado);

    List<Negocio> findAllByOrderByNombreAsc();

    List<Negocio> findByEstadoOrderByNombreAsc(EstadoNegocio estado);

    long countByEstado(EstadoNegocio estado);
}
