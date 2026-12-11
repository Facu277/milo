package com.milo.repository;

import com.milo.domain.entity.NotificacionSimulada;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Bandeja de emails simulados. En esta fase solo se usa el {@code count()} global para la
 * auditoría del Owner; las consultas por negocio llegan con NotificacionSimuladaService.
 */
public interface NotificacionSimuladaRepository extends JpaRepository<NotificacionSimulada, UUID> {
}
