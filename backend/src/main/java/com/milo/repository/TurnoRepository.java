package com.milo.repository;

import com.milo.domain.entity.Turno;
import com.milo.repository.projection.ConteoPorEstado;
import com.milo.repository.projection.ConteoPorNegocio;
import com.milo.repository.projection.ConteoPorNegocioEstado;
import com.milo.repository.projection.MontoPorNegocio;
import com.milo.repository.projection.ResumenTurnosCliente;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Turnos. En esta fase: métricas (Owner), cartera del ADMIN y cálculo de disponibilidad.
 * La reserva, el pago y la cancelación se agregan en la fase del motor de turnos.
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
 * Supuesto para el motor de turnos: {@code metodoPago} solo se completa al acreditarse el pago.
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
     * BD), salvo los PENDIENTE_PAGO cuyo bloqueo de 15 min ya venció aunque el scheduler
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
}
