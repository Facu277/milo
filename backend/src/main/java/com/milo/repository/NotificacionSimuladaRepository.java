package com.milo.repository;

import com.milo.domain.entity.NotificacionSimulada;
import com.milo.domain.enums.TipoNotificacion;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    // ------------------------------------------------------------------
    // Derechos ARCO del propio cliente (PrivacidadArcoService)
    // ------------------------------------------------------------------

    /** Subconsulta: ids de los turnos del cliente. */
    String TURNOS_DEL_CLIENTE = "(select t.id from Turno t where t.cliente.id = :clienteId)";

    /**
     * Notificaciones recibidas por el cliente (exportación ARCO): las asociadas a sus turnos o
     * dirigidas a su email actual (ya normalizado), más recientes primero.
     */
    @EntityGraph(attributePaths = {"negocio", "turno"})
    @Query("select n from NotificacionSimulada n where n.turno.id in " + TURNOS_DEL_CLIENTE
            + " or lower(n.destinatarioEmail) = :email order by n.enviadoAt desc, n.id desc")
    List<NotificacionSimulada> findRecibidasPorCliente(@Param("clienteId") UUID clienteId,
            @Param("email") String emailNormalizado);

    /**
     * Rectificación ARCO del email: la bandeja del cliente se resuelve por destinatario, así
     * que sus emails simulados pasan al email nuevo (si no, perdería acceso a ellos).
     *
     * @return cantidad de notificaciones actualizadas
     */
    @Modifying(flushAutomatically = true)
    @Query("update NotificacionSimulada n set n.destinatarioEmail = :nuevo "
            + "where lower(n.destinatarioEmail) = :anterior and (n.turno is null or n.turno.id in "
            + TURNOS_DEL_CLIENTE + ")")
    int reasignarDestinatario(@Param("clienteId") UUID clienteId, @Param("anterior") String emailAnteriorNormalizado,
            @Param("nuevo") String emailNuevo);

    /**
     * Supresión ARCO: disocia los emails simulados del cliente. El destinatario pasa al email
     * anonimizado y el cuerpo (que incluye nombre y datos del turno) se reemplaza por un texto
     * neutro. Se conservan tipo, asunto (negocio y servicio), turno y fecha de envío: auditoría
     * de la bandeja y unicidad del recordatorio de 48 hs por turno.
     *
     * @return cantidad de notificaciones disociadas
     */
    @Modifying(flushAutomatically = true)
    @Query("update NotificacionSimulada n set n.destinatarioEmail = :emailAnonimo, n.cuerpoHtml = :cuerpoNeutro "
            + "where n.turno.id in " + TURNOS_DEL_CLIENTE + " or lower(n.destinatarioEmail) = :emailAnterior")
    int disociarDeCliente(@Param("clienteId") UUID clienteId, @Param("emailAnterior") String emailAnteriorNormalizado,
            @Param("emailAnonimo") String emailAnonimo, @Param("cuerpoNeutro") String cuerpoNeutro);
}
