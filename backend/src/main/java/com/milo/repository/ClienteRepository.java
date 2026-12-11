package com.milo.repository;

import com.milo.domain.entity.Cliente;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Clientes (entidad global). Las consultas de cartera del ADMIN NO van acá sin filtro:
 * pasan por el vínculo {@code cliente_negocio} ({@link ClienteNegocioRepository}).
 *
 * <p>Las búsquedas por email reciben el email YA normalizado y comparan contra
 * {@code lower(email)} para usar el índice {@code uk_clientes_email_lower} (V4).
 */
public interface ClienteRepository extends JpaRepository<Cliente, UUID> {

    @Query("select c from Cliente c where lower(c.email) = :email and c.anonimizado = false")
    Optional<Cliente> findByEmailNormalizadoAndAnonimizadoFalse(@Param("email") String emailNormalizado);

    @Query("select case when count(c) > 0 then true else false end from Cliente c where lower(c.email) = :email")
    boolean existsByEmailNormalizado(@Param("email") String emailNormalizado);

    Optional<Cliente> findByIdAndAnonimizadoFalse(UUID id);

    boolean existsByIdAndAnonimizadoFalse(UUID id);

    /** Métricas globales del Owner: clientes con datos personales vigentes. */
    long countByAnonimizadoFalse();
}
