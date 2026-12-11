package com.milo.service;

import com.milo.config.ClockConfig;
import com.milo.config.security.AuthContext;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.TipoNotificacion;
import com.milo.dto.notificacion.RecordatorioSimulacionResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.repository.NotificacionSimuladaRepository;
import com.milo.repository.TurnoRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Email 2 — recordatorio de 48 hs (docs/03 §3.2).
 *
 * <ul>
 *   <li>Ventana {@code (now + 48 h, now + 49 h]}: corriendo cada hora, cada turno cae en
 *       exactamente una pasada y el email sale con al menos 48 hs de anticipación, así el botón
 *       "Reprogramar" cumple la regla de 48 hs al recibirlo.</li>
 *   <li>Solo turnos {@code CONFIRMADO} que no estén esperando la decisión del cliente por una
 *       emergencia del prestador.</li>
 *   <li>Sin duplicados: control previo + índice único {@code uk_notificaciones_recordatorio_48hs};
 *       cada recordatorio se registra en su propia transacción
 *       ({@link NotificacionSimuladaService#registrarRecordatorio48hs}) y la violación del índice
 *       se cuenta como omitido sin abortar la pasada.</li>
 * </ul>
 * No es transaccional a propósito: cada recordatorio confirma (o falla) por separado.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Recordatorio48HsService {

    public static final Duration INICIO_VENTANA = Duration.ofHours(48);
    public static final Duration FIN_VENTANA = Duration.ofHours(49);
    public static final String CODIGO_RECORDATORIO_NO_APLICA = "RECORDATORIO_NO_APLICA";
    public static final String CODIGO_RECORDATORIO_YA_ENVIADO = "RECORDATORIO_YA_ENVIADO";

    private final TurnoRepository turnoRepository;
    private final NotificacionSimuladaRepository notificacionRepository;
    private final NotificacionSimuladaService notificacionService;
    private final AuthContext authContext;
    private final Clock clock;

    /** Pasada del scheduler: todos los negocios. */
    public RecordatorioSimulacionResponse procesarVentana() {
        return procesar(null);
    }

    /**
     * Disparo manual del MVP ("Simular disparo recordatorio 48 hs") para el negocio del ADMIN.
     * Con {@code turnoId} fuerza el recordatorio de ese turno aunque esté fuera de la ventana,
     * siempre que falten {@code >= 48 hs} (útil para TRN-104, a ~59 h o más).
     *
     * @throws RecursoNoEncontradoException (404) turno de otro negocio
     * @throws ReglaNegocioException        (422) turno no CONFIRMADO, esperando decisión o con menos de 48 hs
     * @throws ConflictoException           (409) el turno ya tiene su recordatorio
     */
    public RecordatorioSimulacionResponse simularDisparo(UUID turnoId) {
        UUID negocioId = authContext.negocioIdActual();
        if (turnoId == null) {
            return procesar(negocioId);
        }
        Turno turno = turnoRepository.findConDetalleByIdAndNegocioId(turnoId, negocioId)
                .orElseThrow(TurnoService::turnoNoEncontrado);
        if (turno.getEstado() != EstadoTurno.CONFIRMADO || ReglasTurno.esperandoDecisionCliente(turno)) {
            throw new ReglaNegocioException(CODIGO_RECORDATORIO_NO_APLICA,
                    "El recordatorio solo se envía para turnos confirmados (estado actual: " + turno.getEstado()
                            + (ReglasTurno.esperandoDecisionCliente(turno) ? ", cancelado por imprevisto" : "") + ").");
        }
        if (!ReglasTurno.cumpleAnticipacion(turno, clock.instant(), INICIO_VENTANA)) {
            throw new ReglaNegocioException(CODIGO_RECORDATORIO_NO_APLICA,
                    "Faltan menos de 48 horas para el turno: el recordatorio ofrecería una reprogramación sin costo "
                            + "que ya no corresponde.");
        }
        if (notificacionRepository.existsByTurnoIdAndTipoEvento(turnoId, TipoNotificacion.RECORDATORIO_48HS)) {
            throw yaEnviado();
        }
        if (!enviar(turno)) {
            throw yaEnviado();
        }
        return new RecordatorioSimulacionResponse(null, null, 1, 1, 0, List.of(turnoId));
    }

    /** @param negocioId {@code null} = todos los negocios (scheduler) */
    RecordatorioSimulacionResponse procesar(UUID negocioId) {
        Instant ahora = clock.instant();
        Instant desde = ahora.plus(INICIO_VENTANA);
        Instant hasta = ahora.plus(FIN_VENTANA);
        var fechaDesde = desde.atZone(ClockConfig.ZONA_ARGENTINA).toLocalDate();
        var fechaHasta = hasta.atZone(ClockConfig.ZONA_ARGENTINA).toLocalDate();
        List<Turno> enFechas = negocioId == null
                ? turnoRepository.findCandidatosRecordatorio(fechaDesde, fechaHasta)
                : turnoRepository.findCandidatosRecordatorioDeNegocio(negocioId, fechaDesde, fechaHasta);
        List<Turno> candidatos = enFechas.stream()
                .filter(t -> {
                    Instant inicio = ReglasTurno.inicio(t);
                    return inicio.isAfter(desde) && !inicio.isAfter(hasta);
                })
                .toList();

        List<UUID> notificados = new ArrayList<>();
        int omitidos = 0;
        for (Turno turno : candidatos) {
            if (enviar(turno)) {
                notificados.add(turno.getId());
            } else {
                omitidos++;
            }
        }
        if (!candidatos.isEmpty()) {
            log.info("Recordatorio 48 hs negocio={} ventana=({}, {}]: candidatos={} enviados={} omitidos={}",
                    negocioId != null ? negocioId : "todos", desde, hasta, candidatos.size(), notificados.size(),
                    omitidos);
        }
        return new RecordatorioSimulacionResponse(
                OffsetDateTime.ofInstant(desde, ClockConfig.ZONA_ARGENTINA),
                OffsetDateTime.ofInstant(hasta, ClockConfig.ZONA_ARGENTINA),
                candidatos.size(), notificados.size(), omitidos, List.copyOf(notificados));
    }

    /** @return {@code true} si se generó; {@code false} si ya existía o el turno dejó de aplicar */
    private boolean enviar(Turno turno) {
        try {
            return notificacionService.registrarRecordatorio48hs(turno.getId());
        } catch (DataIntegrityViolationException ex) {
            if (ReglasTurno.esRecordatorioDuplicado(ex)) {
                log.info("Recordatorio 48 hs del turno {} ya registrado por otra ejecución", turno.getId());
                return false;
            }
            throw ex;
        }
    }

    private static ConflictoException yaEnviado() {
        return new ConflictoException(CODIGO_RECORDATORIO_YA_ENVIADO, "El recordatorio de 48 hs de este turno ya fue enviado.");
    }
}
