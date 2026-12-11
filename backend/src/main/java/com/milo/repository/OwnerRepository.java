package com.milo.repository;

import com.milo.domain.entity.Owner;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Owners de la plataforma.
 *
 * <p>Las búsquedas por email reciben el email YA normalizado ({@code EmailNormalizer}:
 * trim + minúsculas) y comparan contra {@code lower(email)} para usar el índice único
 * funcional {@code uk_owners_email_lower} (V4). Un {@code *IgnoreCase} derivado generaría
 * {@code upper(email) = upper(?)}, que no usa ese índice.
 */
public interface OwnerRepository extends JpaRepository<Owner, UUID> {

    @Query("select o from Owner o where lower(o.email) = :email")
    Optional<Owner> findByEmailNormalizado(@Param("email") String emailNormalizado);

    @Query("select case when count(o) > 0 then true else false end from Owner o where lower(o.email) = :email")
    boolean existsByEmailNormalizado(@Param("email") String emailNormalizado);
}
