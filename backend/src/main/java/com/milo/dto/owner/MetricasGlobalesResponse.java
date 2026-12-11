package com.milo.dto.owner;

import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.EstadoTurno;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Métricas globales SaaS del OWNER (docs/01 §2.1).
 *
 * @param turnosPorEstado        los seis estados, con 0 si no hay turnos
 * @param turnosProcesados       CONFIRMADO + EN_CURSO + FINALIZADO + CANCELADO (docs/01 §2.1)
 * @param facturacionBrutaArs    turnos pagados no reembolsados de toda la plataforma
 * @param rankingNegocios        top de negocios por turnos procesados (desempata la facturación)
 * @param usuariosNegocio        ADMIN + EMPLEADO registrados (total y activos)
 * @param clientesRegistrados    clientes con datos vigentes (excluye anonimizados)
 * @param notificacionesSimuladas volumen de emails simulados enviados (auditoría)
 */
public record MetricasGlobalesResponse(
        Negocios negocios,
        Map<EstadoTurno, Long> turnosPorEstado,
        long turnosProcesados,
        BigDecimal facturacionBrutaArs,
        List<RankingNegocio> rankingNegocios,
        UsuariosNegocio usuariosNegocio,
        long clientesRegistrados,
        long notificacionesSimuladas,
        OffsetDateTime generadoEn) {

    public record Negocios(long total, long habilitados, long deshabilitados) {
    }

    public record UsuariosNegocio(long total, long activos) {
    }

    public record RankingNegocio(
            int posicion,
            UUID negocioId,
            String nombre,
            EstadoNegocio estado,
            long turnosProcesados,
            BigDecimal facturacionBrutaArs) {
    }
}
