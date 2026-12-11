package com.milo.repository;

import com.milo.domain.entity.UsuarioNegocio;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * ADMIN/EMPLEADO de los negocios. Las búsquedas operativas deben filtrar SIEMPRE por
 * {@code negocioId}; la búsqueda por email solo se usa en el login (global por diseño:
 * el email es único y todavía no se conoce el tenant).
 */
public interface UsuarioNegocioRepository extends JpaRepository<UsuarioNegocio, UUID> {

    /** Login: trae el negocio en la misma consulta para validar su estado. */
    @EntityGraph(attributePaths = "negocio")
    Optional<UsuarioNegocio> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** Usuario dentro de su tenant, con el negocio cargado (validación de sesión y perfil). */
    @EntityGraph(attributePaths = "negocio")
    Optional<UsuarioNegocio> findConNegocioByIdAndNegocioId(UUID id, UUID negocioId);
}
