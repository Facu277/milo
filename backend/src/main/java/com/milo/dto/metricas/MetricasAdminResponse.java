package com.milo.dto.metricas;

import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tablero del ADMIN (docs/01 §3) acotado a su negocio y al período {@code [desde, hasta]}
 * (por fecha del turno). Porcentajes de 0 a 100 con 2 decimales; {@code null} cuando el
 * denominador es 0.
 */
public record MetricasAdminResponse(
        UUID negocioId,
        LocalDate desde,
        LocalDate hasta,
        OffsetDateTime generadoEn,
        Economica economica,
        Operativa operativa,
        Clientes clientes) {

    /** Dimensión económica: solo turnos facturables (criterio FACTURABLE de TurnoRepository). */
    public record Economica(
            BigDecimal facturacionTotal,
            BigDecimal facturacionPeriodoAnterior,
            BigDecimal variacionPorcentual,
            long reservasFacturables,
            BigDecimal ticketPromedio,
            List<MontoPorPeriodo> porDia,
            List<MontoPorPeriodo> porSemana,
            List<MontoPorPeriodo> porMes,
            List<IngresoPorServicio> porServicio,
            List<IngresoPorEmpleado> porEmpleado,
            Map<MetodoPago, MontoYCantidad> porMedioDePago,
            BalanceCancelaciones balanceCancelaciones) {
    }

    /** {@code periodo}: día, lunes de la semana ISO o primer día del mes. */
    public record MontoPorPeriodo(LocalDate periodo, BigDecimal total, long cantidad) {
    }

    public record IngresoPorServicio(UUID servicioId, String servicioNombre, BigDecimal total, long cantidad) {
    }

    public record IngresoPorEmpleado(UUID empleadoId, String empleadoNombre, BigDecimal total, long cantidad) {
    }

    public record MontoYCantidad(BigDecimal total, long cantidad) {
    }

    /**
     * Retenido: cancelaciones del cliente pagadas y no reembolsadas. Reembolsado: cancelaciones
     * por emergencia del negocio (EMPLEADO/ADMIN) con {@code reembolsado = true}.
     */
    public record BalanceCancelaciones(
            BigDecimal retenidoPorCancelacionesCliente,
            long cantidadRetenidas,
            BigDecimal reembolsadoPorEmergencias,
            long cantidadReembolsadas,
            BigDecimal balanceNeto) {
    }

    /**
     * Dimensión operativa sobre los turnos "reales" del período: excluye {@code PENDIENTE_PAGO}
     * y los checkouts vencidos ({@code SISTEMA_EXPIRACION}).
     */
    public record Operativa(
            long totalTurnos,
            Map<EstadoTurno, ConteoYPorcentaje> porEstado,
            BigDecimal tasaCancelacion,
            BigDecimal tasaReprogramacion,
            long esperandoDecisionCliente,
            List<MotivoCancelacion> rankingMotivosCancelacion,
            List<OcupacionEmpleado> ocupacionPorEmpleado,
            List<DemandaPorHora> demandaPorHora,
            List<DemandaPorDia> demandaPorDiaSemana) {
    }

    public record ConteoYPorcentaje(long cantidad, BigDecimal porcentaje) {
    }

    public record MotivoCancelacion(CanceladoPor canceladoPor, String motivo, long cantidad) {
    }

    /** Ocupación = minutos reservados / minutos disponibles configurados en agenda (período). */
    public record OcupacionEmpleado(
            UUID empleadoId,
            String empleadoNombre,
            long minutosReservados,
            long minutosDisponibles,
            BigDecimal tasaOcupacion) {
    }

    public record DemandaPorHora(int hora, long cantidad) {
    }

    public record DemandaPorDia(DayOfWeek dia, long cantidad) {
    }

    /**
     * Crecimiento de clientes. Nuevos: atendidos en el período cuyo vínculo con el negocio
     * ({@code cliente_negocio.primer_turno_at}) nació dentro del período; recurrentes: el resto.
     * Retención: clientes de la cartera con 2 o más turnos FINALIZADOS (histórico del negocio).
     */
    public record Clientes(
            long clientesAtendidos,
            long nuevos,
            long recurrentes,
            long clientesEnCartera,
            long clientesRetenidos,
            BigDecimal tasaRetencion,
            List<TopCliente> topPorFrecuencia,
            List<TopCliente> topPorGasto) {
    }

    public record TopCliente(UUID clienteId, String nombre, long turnos, BigDecimal gastoTotal) {
    }
}
