package com.milo.repository;

import com.milo.domain.entity.NotificacionSimulada;
import com.milo.domain.enums.TipoNotificacion;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Bandeja de emails simulados. Vistas por rol: CLIENTE por email destinatario, ADMIN por
 * negocio, OWNER todas ({@code count()} global para la auditoría del Owner).
 */
public interface NotificacionSimuladaRepository extends JpaRepository<NotificacionSimulada, UUID> {

    /** Control previo del recordatorio único por turno (respaldado por uk_notificaciones_recordatorio_48hs). */
    boolean existsByTurnoIdAndTipoEvento(UUID turnoId, TipoNotificacion tipoEvento);

    @EntityGraph(attributePaths = {"negocio", "turno"})
    Page<NotificacionSimulada> findByNegocioId(UUID negocioId, Pageable pageable);

    /** Recibe el email YA normalizado (trim + minúsculas). */
    @EntityGraph(attributePaths = {"negocio", "turno"})
    @Query(value = "select n from NotificacionSimulada n where lower(n.destinatarioEmail) = :email",
            countQuery = "select count(n) from NotificacionSimulada n where lower(n.destinatarioEmail) = :email")
    Page<NotificacionSimulada> findDeDestinatario(@Param("email") String emailNormalizado, Pageable pageable);

    @EntityGraph(attributePaths = {"negocio", "turno"})
    @Query(value = "select n from NotificacionSimulada n", countQuery = "select count(n) from NotificacionSimulada n")
    Page<NotificacionSimulada> findTodas(Pageable pageable);
}
