package com.milo.repository;

import com.milo.domain.entity.Negocio;
import com.milo.domain.enums.EstadoNegocio;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NegocioRepository extends JpaRepository<Negocio, UUID> {

    Optional<Negocio> findByIdAndEstado(UUID id, EstadoNegocio estado);
}
