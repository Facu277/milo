package com.milo.repository;

import com.milo.domain.entity.Cliente;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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

    /**
     * Vigencia de la sesión del CLIENTE: la cuenta existe, no fue anonimizada y su email
     * actual coincide con el del token (un cambio de email por rectificación ARCO invalida
     * los tokens emitidos con el email anterior).
     */
    @Query("select case when count(c) > 0 then true else false end from Cliente c "
            + "where c.id = :id and lower(c.email) = :email and c.anonimizado = false")
    boolean existsVigenteByIdAndEmail(@Param("id") UUID id, @Param("email") String emailNormalizado);

    /**
     * {@code SELECT ... FOR UPDATE} del cliente: serializa rectificación y supresión ARCO de la
     * misma cuenta (una segunda supresión concurrente ve {@code anonimizado = true}) y los inicios
     * de checkout concurrentes del mismo cliente (límite de reservas pendientes).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cliente c where c.id = :id")
    Optional<Cliente> bloquearPorId(@Param("id") UUID id);

    /** Métricas globales del Owner: clientes con datos personales vigentes. */
    long countByAnonimizadoFalse();
}
