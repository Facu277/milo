package com.milo.repository;

import com.milo.domain.entity.Cliente;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Clientes (entidad global). Las consultas de cartera del ADMIN NO van acá sin filtro:
 * deben pasar por el vínculo {@code cliente_negocio} (fase de cartera de clientes).
 */
public interface ClienteRepository extends JpaRepository<Cliente, UUID> {

    Optional<Cliente> findByEmailIgnoreCaseAndAnonimizadoFalse(String email);

    boolean existsByEmailIgnoreCase(String email);

    Optional<Cliente> findByIdAndAnonimizadoFalse(UUID id);

    boolean existsByIdAndAnonimizadoFalse(UUID id);
}
