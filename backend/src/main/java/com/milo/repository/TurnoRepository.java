package com.milo.repository;

import com.milo.domain.entity.Turno;
import com.milo.repository.projection.ConteoPorCliente;
import com.milo.repository.projection.ConteoPorEstado;
import com.milo.repository.projection.ConteoPorNegocio;
import com.milo.repository.projection.ConteoPorNegocioEstado;
import com.milo.repository.projection.MontoPorNegocio;
import com.milo.repository.projection.ResumenTurnosCliente;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

/**
 * Turnos: métricas (Owner y Admin), cartera del ADMIN, disponibilidad y motor de turnos
 * (reserva, pago, cancelación, schedulers). Toda consulta operativa filtra por negocio o por
 * cliente; un turno ajeno se comporta como inexistente (404).
 *
 * <p>Las modificaciones toman el turno con {@code bloquear*} ({@code SELECT ... FOR UPDATE}
 * sin joins) para serializar pago, cancelación y expiración del mismo turno.
 *
 * <h2>Criterio de facturación bruta ({@link #FACTURABLE})</h2>
 * Un turno suma a la facturación si se pagó y el dinero no se devolvió:
 * <ul>
 *   <li>{@code CONFIRMADO}, {@code EN_CURSO}, {@code FINALIZADO}: pagados (no hay estado
 *       intermedio: confirmado implica pago acreditado).</li>
 *   <li>{@code CANCELADO} con {@code metodoPago} informado y no cancelado por
 *       {@code SISTEMA_EXPIRACION}: se pagó y luego se canceló (p. ej. el cliente, con
 *       retención del 100 %).</li>
 *   <li>Siempre con {@code reembolsado = false}.</li>
 *   <li>{@code REPROGRAMADO} NO suma: su pago se traslada al turno nuevo (se contaría dos veces).</li>
 * </ul>
 * Invariante del motor de turnos: {@code metodoPago} solo se completa al acreditarse el pago
 * (PagoSimuladoService) o en el alta manual confirmada del ADMIN.
 */
public interface TurnoRepository extends JpaRepository<Turno, UUID> {

    String ESTADO = "com.milo.domain.enums.EstadoTurno.";
    String CANCELADO_POR = "com.milo.domain.enums.CanceladoPor.";

    String FACTURABLE = "t.reembolsado = false and ("
            + "t.estado in (" + ESTADO + "CONFIRMADO, " + ESTADO + "EN_CURSO, " + ESTADO + "FINALIZADO) "
            + "or (t.estado = " + ESTADO + "CANCELADO and t.metodoPago is not null "
            + "and t.canceladoPor <> " + CANCELADO_POR + "SISTEMA_EXPIRACION))";

    /** Volumen "procesado" según docs/01 §2.1. */
    String PROCESADO = "t.estado in (" + ESTADO + "CONFIRMADO, " + ESTADO + "EN_CURSO, "
            + ESTADO + "FINALIZADO, " + ESTADO + "CANCELADO)";

    // ------------------------------------------------------------------
    // Métricas
    // ------------------------------------------------------------------

    @Query("select t.estado as estado, count(t) as total from Turno t group by t.estado")
    List<ConteoPorEstado> contarPorEstado();

    @Query("select t.estado as estado, count(t) as total from Turno t "
            + "where t.negocio.id = :negocioId group by t.estado")
    List<ConteoPorEstado> contarPorEstadoDeNegocio(@Param("negocioId") UUID negocioId);

    @Query("select t.negocio.id as negocioId, t.estado as estado, count(t) as total from Turno t "
            + "group by t.negocio.id, t.estado")
    List<ConteoPorNegocioEstado> contarPorNegocioYEstado();

    @Query("select t.negocio.id as negocioId, count(t) as total from Turno t where " + PROCESADO
            + " group by t.negocio.id")
    List<ConteoPorNegocio> contarProcesadosPorNegocio();

    @Query("select coalesce(sum(t.montoArs), 0) from Turno t where " + FACTURABLE)
    BigDecimal facturacionBrutaGlobal();

    @Query("select coalesce(sum(t.montoArs), 0) from Turno t where t.negocio.id = :negocioId and " + FACTURABLE)
    BigDecimal facturacionBrutaDeNegocio(@Param("negocioId") UUID negocioId);

    @Query("select t.negocio.id as negocioId, sum(t.montoArs) as total from Turno t where " + FACTURABLE
            + " group by t.negocio.id")
    List<MontoPorNegocio> facturacionBrutaPorNegocio();

    // ------------------------------------------------------------------
    // Disponibilidad
    // ------------------------------------------------------------------

    /**
     * Turnos que ocupan la agenda de los empleados en una fecha: todos los activos
     * (estado distinto de CANCELADO/REPROGRAMADO, igual que la exclusion constraint de la
     * BD), salvo los PENDIENTE_PAGO cuyo bloqueo de 10 min ya venció aunque el scheduler
     * todavía no los haya liberado. Vencido = bloqueoExpiraEn &lt; ahora (doc 02 §2.4), por
     * eso un bloqueo que vence justo en este instante todavía bloquea (&gt;=).
     */
    @Query("select t from Turno t where t.negocio.id = :negocioId and t.empleado.id in :empleadoIds "
            + "and t.fecha = :fecha "
            + "and t.estado not in (" + ESTADO + "CANCELADO, " + ESTADO + "REPROGRAMADO) "
            + "and (t.estado <> " + ESTADO + "PENDIENTE_PAGO or t.bloqueoExpiraEn >= :ahora)")
    List<Turno> findBloqueantes(@Param("negocioId") UUID negocioId,
            @Param("empleadoIds") Collection<UUID> empleadoIds,
            @Param("fecha") LocalDate fecha,
            @Param("ahora") OffsetDateTime ahora);

    // ------------------------------------------------------------------
    // Cartera de clientes del ADMIN (siempre por negocio)
    // ------------------------------------------------------------------

    @Query("select t from Turno t join fetch t.servicio join fetch t.empleado "
            + "where t.negocio.id = :negocioId and t.cliente.id = :clienteId "
            + "order by t.fecha desc, t.horaInicio desc")
    List<Turno> findHistorialDeCliente(@Param("negocioId") UUID negocioId, @Param("clienteId") UUID clienteId);

    /** Turnos reales por cliente (excluye checkouts pendientes y los expirados sin pagar). */
    @Query("select t.cliente.id as clienteId, count(t) as totalTurnos, max(t.fecha) as ultimoTurno from Turno t "
            + "where t.negocio.id = :negocioId and t.estado <> " + ESTADO + "PENDIENTE_PAGO "
            + "and (t.canceladoPor is null or t.canceladoPor <> " + CANCELADO_POR + "SISTEMA_EXPIRACION) "
            + "group by t.cliente.id")
    List<ResumenTurnosCliente> resumirPorCliente(@Param("negocioId") UUID negocioId);

    // ------------------------------------------------------------------
    // Motor de turnos: búsquedas
    // ------------------------------------------------------------------

    boolean existsByCodigoReserva(String codigoReserva);

    /** Sin filtro de tenant: solo para procesos del sistema (recordatorio de 48 hs). */
    @EntityGraph(attributePaths = {"negocio", "cliente", "empleado", "servicio"})
    Optional<Turno> findConDetalleById(UUID id);

    @EntityGraph(attributePaths = {"negocio", "cliente", "empleado", "servicio"})
    Optional<Turno> findConDetalleByIdAndNegocioId(UUID id, UUID negocioId);

    @EntityGraph(attributePaths = {"negocio", "cliente", "empleado", "servicio"})
    Optional<Turno> findConDetalleByIdAndClienteId(UUID id, UUID clienteId);

    /** "Mis Turnos" del cliente (todos los negocios), más recientes primero. */
    @Query("select t from Turno t join fetch t.negocio join fetch t.servicio join fetch t.empleado "
            + "where t.cliente.id = :clienteId order by t.fecha desc, t.horaInicio desc")
    List<Turno> findDeCliente(@Param("clienteId") UUID clienteId);

    /** Agenda global del negocio en un rango de fechas (ADMIN) y base de las métricas. */
    @Query("select t from Turno t join fetch t.servicio join fetch t.empleado join fetch t.cliente "
            + "where t.negocio.id = :negocioId and t.fecha between :desde and :hasta "
            + "order by t.fecha, t.horaInicio")
    List<Turno> findDeNegocioEntreFechas(@Param("negocioId") UUID negocioId,
            @Param("desde") LocalDate desde,
            @Param("hasta") LocalDate hasta);

    /** Turnos de un prestador en un rango de fechas (vista aislada del EMPLEADO). */
    @Query("select t from Turno t join fetch t.servicio join fetch t.empleado join fetch t.cliente "
            + "where t.negocio.id = :negocioId and t.empleado.id = :empleadoId "
            + "and t.fecha between :desde and :hasta order by t.fecha, t.horaInicio")
    List<Turno> findDeEmpleadoEntreFechas(@Param("negocioId") UUID negocioId,
            @Param("empleadoId") UUID empleadoId,
            @Param("desde") LocalDate desde,
            @Param("hasta") LocalDate hasta);

    // ------------------------------------------------------------------
    // Motor de turnos: bloqueo de fila para modificar
    // ------------------------------------------------------------------

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Turno t where t.id = :id and t.cliente.id = :clienteId")
    Optional<Turno> bloquearDeCliente(@Param("id") UUID id, @Param("clienteId") UUID clienteId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Turno t where t.id = :id and t.negocio.id = :negocioId")
    Optional<Turno> bloquearDeNegocio(@Param("id") UUID id, @Param("negocioId") UUID negocioId);

    /**
     * PENDIENTE_PAGO con el bloqueo vencido ({@code bloqueoExpiraEn < ahora}) para el
     * LiberacionBloqueosScheduler. {@code SKIP LOCKED} (timeout -2): si un pago está
     * tomando el turno en este instante, se lo saltea y se reevalúa en la próxima pasada.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select t from Turno t where t.estado = " + ESTADO + "PENDIENTE_PAGO and t.bloqueoExpiraEn < :ahora")
    List<Turno> bloquearPendientesVencidos(@Param("ahora") OffsetDateTime ahora);

    /**
     * Liberación perezosa al ocupar un horario: {@code PENDIENTE_PAGO} vencidos
     * ({@code bloqueoExpiraEn < ahora}, mismo borde que {@link #bloquearPendientesVencidos}) del
     * MISMO negocio y empleado en la fecha. El solape horario lo filtra el servicio en Java.
     *
     * <p><b>Sin parámetros {@code LocalTime} a propósito:</b> con la JVM en UTC y
     * {@code hibernate.jdbc.time_zone = America/Argentina/Buenos_Aires}, Hibernate corre 3 hs los
     * parámetros {@code LocalTime} de JPQL (no así la lectura/escritura de las columnas TIME de la
     * entidad), y la comparación de horas en SQL dejaba de encontrar el vencido (o encontraba
     * otro). Ver {@code ServidorEnUtcIT}.
     *
     * <p>{@code FOR UPDATE} que ESPERA (sin {@code SKIP LOCKED}): si el scheduler o un pago tienen
     * la fila tomada, la reserva espera su commit y PostgreSQL reevalúa el {@code WHERE} sobre la
     * versión nueva (ya {@code CANCELADO} → no se devuelve). Con {@code SKIP LOCKED} la fila
     * salteada seguiría {@code PENDIENTE_PAGO} y el INSERT chocaría al instante con el índice
     * parcial (409 espurio). {@code order by t.id}: dos reservas que toman las mismas filas lo
     * hacen en el mismo orden (sin deadlock entre ellas); el scheduler nunca espera.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Turno t where t.negocio.id = :negocioId and t.empleado.id = :empleadoId "
            + "and t.fecha = :fecha and t.estado = " + ESTADO + "PENDIENTE_PAGO and t.bloqueoExpiraEn < :ahora "
            + "order by t.id")
    List<Turno> bloquearPendientesVencidosDeEmpleadoEnFecha(@Param("negocioId") UUID negocioId,
            @Param("empleadoId") UUID empleadoId,
            @Param("fecha") LocalDate fecha,
            @Param("ahora") OffsetDateTime ahora);

    // ------------------------------------------------------------------
    // Recordatorio de 48 hs
    // ------------------------------------------------------------------

    /**
     * Candidatos al recordatorio: CONFIRMADO sin cancelación por emergencia pendiente
     * ({@code canceladoPor is null}) en un rango de fechas; la ventana exacta
     * {@code (now + 48 h, now + 49 h]} se filtra en el servicio.
     */
    @Query("select t from Turno t where t.estado = " + ESTADO + "CONFIRMADO and t.canceladoPor is null "
            + "and t.fecha between :desde and :hasta")
    List<Turno> findCandidatosRecordatorio(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

    @Query("select t from Turno t where t.negocio.id = :negocioId and t.estado = " + ESTADO + "CONFIRMADO "
            + "and t.canceladoPor is null and t.fecha between :desde and :hasta")
    List<Turno> findCandidatosRecordatorioDeNegocio(@Param("negocioId") UUID negocioId,
            @Param("desde") LocalDate desde,
            @Param("hasta") LocalDate hasta);

    // ------------------------------------------------------------------
    // Métricas del ADMIN (mismo criterio FACTURABLE que el Owner)
    // ------------------------------------------------------------------

    @Query("select t from Turno t join fetch t.servicio join fetch t.empleado join fetch t.cliente "
            + "where t.negocio.id = :negocioId and t.fecha between :desde and :hasta and " + FACTURABLE
            + " order by t.fecha, t.horaInicio")
    List<Turno> findFacturablesDeNegocioEntre(@Param("negocioId") UUID negocioId,
            @Param("desde") LocalDate desde,
            @Param("hasta") LocalDate hasta);

    @Query("select coalesce(sum(t.montoArs), 0) from Turno t "
            + "where t.negocio.id = :negocioId and t.fecha between :desde and :hasta and " + FACTURABLE)
    BigDecimal facturacionDeNegocioEntre(@Param("negocioId") UUID negocioId,
            @Param("desde") LocalDate desde,
            @Param("hasta") LocalDate hasta);

    /** Turnos FINALIZADOS por cliente en el negocio (tasa de retención: 2 o más). */
    @Query("select t.cliente.id as clienteId, count(t) as total from Turno t "
            + "where t.negocio.id = :negocioId and t.estado = " + ESTADO + "FINALIZADO group by t.cliente.id")
    List<ConteoPorCliente> contarFinalizadosPorCliente(@Param("negocioId") UUID negocioId);

    // ------------------------------------------------------------------
    // Supresión ARCO del cliente (PrivacidadArcoService)
    // ------------------------------------------------------------------

    /**
     * Turnos no terminales del cliente ({@code PENDIENTE_PAGO}, {@code CONFIRMADO},
     * {@code EN_CURSO}) tomados con {@code FOR UPDATE}, para serializar la supresión con un pago
     * o una cancelación concurrente del mismo turno.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Turno t where t.cliente.id = :clienteId and t.estado in (" + ESTADO + "PENDIENTE_PAGO, "
            + ESTADO + "CONFIRMADO, " + ESTADO + "EN_CURSO)")
    List<Turno> bloquearNoTerminalesDeCliente(@Param("clienteId") UUID clienteId);

    long countByClienteId(UUID clienteId);

    /** Checkouts abiertos del cliente: {@code PENDIENTE_PAGO} cuyo bloqueo sigue vigente ({@code >= ahora}). */
    @Query("select count(t) from Turno t where t.cliente.id = :clienteId and t.estado = " + ESTADO
            + "PENDIENTE_PAGO and t.bloqueoExpiraEn >= :ahora")
    long contarPendientesVigentesDeCliente(@Param("clienteId") UUID clienteId, @Param("ahora") OffsetDateTime ahora);

    /**
     * Supresión ARCO: el nombre del comprobante de transferencia lo eligió el cliente al subirlo
     * y puede contener datos personales; se reemplaza por uno neutro conservando que existió.
     *
     * @return cantidad de turnos actualizados
     */
    @Modifying(flushAutomatically = true)
    @Query("update Turno t set t.comprobanteUrl = concat(:prefijo, t.codigoReserva, '/comprobante-suprimido') "
            + "where t.cliente.id = :clienteId and t.comprobanteUrl is not null")
    int disociarComprobantesDeCliente(@Param("clienteId") UUID clienteId, @Param("prefijo") String prefijo);

    /**
     * Supresión ARCO: reemplaza por {@code :neutro} el motivo de cancelación de los turnos que
     * canceló el propio cliente ({@code canceladoPor = CLIENTE}) cuando el texto NO es uno de los
     * generados por el sistema ({@code :textosSistema}). Esos textos fijos no contienen datos
     * personales y se conservan como contexto contable (p. ej. "importe retenido").
     *
     * @return cantidad de turnos actualizados
     */
    @Modifying(flushAutomatically = true)
    @Query("update Turno t set t.motivoCancelacion = :neutro "
            + "where t.cliente.id = :clienteId and t.canceladoPor = " + CANCELADO_POR + "CLIENTE "
            + "and t.motivoCancelacion is not null and t.motivoCancelacion not in :textosSistema")
    int disociarMotivosEscritosPorCliente(@Param("clienteId") UUID clienteId, @Param("neutro") String neutro,
            @Param("textosSistema") Collection<String> textosSistema);

    /**
     * Supresión ARCO: turnos del cliente con un motivo de cancelación redactado por el personal
     * del negocio ({@code EMPLEADO} / {@code ADMIN}). El servicio quita de ese texto los
     * identificadores literales del titular sin borrar el motivo (lo exige
     * {@code ck_turnos_motivo_empleado} y justifica el reembolso).
     */
    @Query("select t from Turno t where t.cliente.id = :clienteId and t.motivoCancelacion is not null "
            + "and t.canceladoPor in (" + CANCELADO_POR + "EMPLEADO, " + CANCELADO_POR + "ADMIN)")
    List<Turno> findConMotivoDelNegocioDeCliente(@Param("clienteId") UUID clienteId);
}
