package com.milo.service;

import com.milo.config.ReservaProperties;
import com.milo.config.security.AuthContext;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.agenda.SlotDisponibleResponse;
import com.milo.dto.turno.CancelacionClienteRequest;
import com.milo.dto.turno.MotivoCancelacionRequest;
import com.milo.dto.turno.ReprogramacionRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.PoliticaReprogramacionException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SlotNoDisponibleException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.exception.TransicionEstadoInvalidaException;
import com.milo.repository.TurnoRepository;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Política asimétrica de cancelación y reprogramación (docs/03 §2).
 *
 * <table>
 *   <caption>Escenarios</caption>
 *   <tr><th>Quién / cuándo</th><th>Resultado</th></tr>
 *   <tr><td>Cliente reprograma con {@code >= 48 hs}</td>
 *       <td>original {@code REPROGRAMADO}; nuevo turno {@code CONFIRMADO} con el mismo pago</td></tr>
 *   <tr><td>Cliente reprograma con {@code < 48 hs}</td>
 *       <td>{@link PoliticaReprogramacionException} (422)</td></tr>
 *   <tr><td>Cliente cancela el checkout antes de pagar ({@code PENDIENTE_PAGO})</td>
 *       <td>{@code CANCELADO}, {@code canceladoPor = CLIENTE}, sin confirmación previa: el
 *           horario se libera al instante sin esperar los 10 min del bloqueo</td></tr>
 *   <tr><td>Cliente cancela un turno pagado (cualquier momento)</td>
 *       <td>{@code CANCELADO}, {@code canceladoPor = CLIENTE}, {@code reembolsado = false};
 *           exige {@code aceptoNoReembolso = true} (no se exige si el turno espera su decisión
 *           tras una emergencia: ahí se reembolsa el 100 %)</td></tr>
 *   <tr><td>Emergencia del prestador (EMPLEADO, o ADMIN)</td>
 *       <td>motivo obligatorio + Email 3; el turno queda {@code CONFIRMADO} marcado con
 *           {@code canceladoPor}/{@code motivo} = "esperando decisión del cliente"
 *           (ver {@link ReglasTurno})</td></tr>
 *   <tr><td>Cliente tras la emergencia</td>
 *       <td>reprograma sin cargo (sin regla de 48 hs) o cancela con reembolso del 100 %
 *           ({@code reembolsado = true})</td></tr>
 * </table>
 *
 * <h2>Cancelación por el ADMIN (con motivo)</h2>
 * <ul>
 *   <li>{@code PENDIENTE_PAGO}: {@code CANCELADO} por {@code ADMIN} (no hubo pago, sin email).</li>
 *   <li>{@code CONFIRMADO}: mismo circuito que la emergencia del prestador
 *       ({@code canceladoPor = ADMIN}, Email 3): el cliente no pierde su dinero si cancela el negocio.</li>
 *   <li>{@code CONFIRMADO} ya esperando decisión: cierre forzado {@code CANCELADO} con reembolso
 *       del 100 % (salida para turnos en los que el cliente nunca respondió).</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CancelacionService {

    public static final String CODIGO_MISMO_HORARIO = "MISMO_HORARIO";
    public static final String CODIGO_CONFIRMACION_NO_REEMBOLSO = "CONFIRMACION_NO_REEMBOLSO_REQUERIDA";
    public static final String CODIGO_REEMBOLSO_NO_CORRESPONDE = "REEMBOLSO_NO_CORRESPONDE";
    public static final String CODIGO_MOTIVO_REQUERIDO = "MOTIVO_CANCELACION_REQUERIDO";
    public static final String CODIGO_EMERGENCIA_NO_APLICA = "CANCELACION_EMERGENCIA_NO_APLICA";
    public static final String CODIGO_EMERGENCIA_YA_NOTIFICADA = "CANCELACION_EMERGENCIA_YA_NOTIFICADA";

    static final String MOTIVO_CLIENTE_CON_PAGO =
            "Cancelación definitiva del cliente sin reprogramar. Importe retenido según política de no devolución.";
    static final String MOTIVO_CLIENTE_SIN_PAGO = "Checkout abandonado por el cliente antes de pagar.";

    private final TurnoRepository turnoRepository;
    private final TurnoService turnoService;
    private final NotificacionSimuladaService notificacionService;
    private final ReservaProperties reservaProperties;
    private final AuthContext authContext;
    private final Clock clock;

    // ------------------------------------------------------------------
    // CLIENTE
    // ------------------------------------------------------------------

    /**
     * Reprograma un turno CONFIRMADO del cliente a otro horario libre del mismo servicio,
     * trasladando el 100 % del pago. Sin regla de 48 hs si el turno espera la decisión del
     * cliente tras una emergencia del prestador.
     *
     * @throws RecursoNoEncontradoException      (404) turno de otro cliente o empleado ajeno
     * @throws TransicionEstadoInvalidaException (422) el turno no está CONFIRMADO
     * @throws PoliticaReprogramacionException   (422) faltan menos de 48 hs
     * @throws SolicitudInvalidaException        (400) mismo horario y prestador
     * @throws SlotNoDisponibleException         (409) nuevo horario ocupado
     */
    @Transactional
    public TurnoResponse reprogramarPorCliente(UUID turnoId, ReprogramacionRequest request) {
        Turno original = bloquearTurnoDelCliente(turnoId);
        if (!original.getEstado().puedeTransicionarA(EstadoTurno.REPROGRAMADO)) {
            throw new TransicionEstadoInvalidaException(original.getEstado(), EstadoTurno.REPROGRAMADO);
        }
        boolean porEmergencia = ReglasTurno.esperandoDecisionCliente(original);
        if (!porEmergencia
                && !ReglasTurno.cumpleAnticipacion(original, clock.instant(), reservaProperties.politicaReprogramacion())) {
            throw new PoliticaReprogramacionException(reservaProperties.politicaReprogramacionHoras());
        }
        boolean mismoPrestador = request.empleadoId() == null
                || request.empleadoId().equals(original.getEmpleado().getId());
        if (mismoPrestador && request.fecha().equals(original.getFecha())
                && request.horaInicio().equals(original.getHoraInicio())) {
            throw new SolicitudInvalidaException(CODIGO_MISMO_HORARIO, "Elegí un horario distinto al actual.");
        }
        Negocio negocio = original.getNegocio();
        TurnoService.validarNegocioOperativo(negocio);

        // Primero se libera el horario original (REPROGRAMADO no bloquea) para que el cálculo
        // de disponibilidad y las restricciones de la BD no lo cuenten como ocupado.
        ReglasTurno.transicionar(original, EstadoTurno.REPROGRAMADO);
        turnoRepository.saveAndFlush(original);

        SlotDisponibleResponse slot = turnoService.resolverSlot(negocio, original.getServicio(), request.empleadoId(),
                request.fecha(), request.horaInicio());
        UsuarioNegocio empleado = turnoService.empleadoDelSlot(negocio, slot);
        // Checkouts vencidos que el scheduler todavía no liberó en el nuevo horario (docs/02 §2.4).
        turnoService.liberarBloqueosVencidosQueSolapan(negocio.getId(), slot, request.fecha());
        Turno nuevo = turnoService.nuevoTurno(negocio, original.getCliente(), empleado, original.getServicio(),
                request.fecha(), slot, EstadoTurno.CONFIRMADO);
        nuevo.setMontoArs(original.getMontoArs());
        nuevo.setMetodoPago(original.getMetodoPago());
        nuevo.setComprobanteUrl(original.getComprobanteUrl());
        nuevo = turnoService.guardar(nuevo);
        notificacionService.enviarConfirmacion(nuevo);
        log.info("Turno {} REPROGRAMADO por el cliente → {} ({} {}){}", original.getCodigoReserva(),
                nuevo.getCodigoReserva(), nuevo.getFecha(), nuevo.getHoraInicio(),
                porEmergencia ? " sin cargo por emergencia del negocio" : "");
        return turnoService.aResponse(nuevo);
    }

    /**
     * Cancelación definitiva por el cliente: sin devolución. Si el turno esperaba su decisión
     * tras una emergencia del negocio, se aplica el reembolso del 100 % (la política nunca
     * perjudica al cliente cuando canceló el negocio) y por eso en ese caso NO se exige
     * {@code aceptoNoReembolso}: no hay pérdida que aceptar. Lo mismo vale para un checkout
     * {@code PENDIENTE_PAGO} ("Cancelar reserva" antes de pagar): no hubo pago, y cancelar libera
     * el horario al instante en vez de esperar a que venza el bloqueo.
     *
     * @throws SolicitudInvalidaException        (400) sin {@code aceptoNoReembolso = true} (salvo
     *                                           checkout {@code PENDIENTE_PAGO} o turno esperando
     *                                           decisión tras una emergencia)
     * @throws TransicionEstadoInvalidaException (422) el turno no está PENDIENTE_PAGO ni CONFIRMADO
     */
    @Transactional
    public TurnoResponse cancelarPorCliente(UUID turnoId, CancelacionClienteRequest request) {
        Turno turno = bloquearTurnoDelCliente(turnoId);
        if (ReglasTurno.esperandoDecisionCliente(turno)) {
            return reembolsar(turno, "cliente (eligió cancelar tras la emergencia)");
        }
        // Checkout sin pagar: no hay dinero que retener, el cliente libera el horario al instante.
        boolean sinPago = turno.getEstado() == EstadoTurno.PENDIENTE_PAGO;
        if (!sinPago && (request == null || !Boolean.TRUE.equals(request.aceptoNoReembolso()))) {
            throw new SolicitudInvalidaException(CODIGO_CONFIRMACION_NO_REEMBOLSO,
                    "Debés confirmar que entendés que no se devuelve el dinero abonado.");
        }
        ReglasTurno.transicionar(turno, EstadoTurno.CANCELADO);
        turno.setCanceladoPor(CanceladoPor.CLIENTE);
        turno.setReembolsado(false);
        turno.setMotivoCancelacion(sinPago ? MOTIVO_CLIENTE_SIN_PAGO : MOTIVO_CLIENTE_CON_PAGO);
        turnoRepository.save(turno);
        log.info("Turno {} CANCELADO por el cliente ({})", turno.getCodigoReserva(),
                sinPago ? "checkout abandonado, horario liberado" : "sin reembolso");
        return turnoService.aResponse(turno);
    }

    /**
     * El cliente elige "Cancelar y recibir reembolso del 100 %" (Email 3).
     *
     * @throws ReglaNegocioException (422) el turno no fue cancelado por un imprevisto del negocio
     */
    @Transactional
    public TurnoResponse cancelarConReembolso(UUID turnoId) {
        Turno turno = bloquearTurnoDelCliente(turnoId);
        if (!ReglasTurno.esperandoDecisionCliente(turno)) {
            throw new ReglaNegocioException(CODIGO_REEMBOLSO_NO_CORRESPONDE,
                    "El reembolso del 100% solo corresponde cuando el negocio cancela el turno por un imprevisto.");
        }
        return reembolsar(turno, "cliente");
    }

    // ------------------------------------------------------------------
    // EMPLEADO (o ADMIN que presta): emergencia sobre SUS turnos
    // ------------------------------------------------------------------

    /**
     * Cancelación por emergencia del prestador autenticado sobre un turno propio CONFIRMADO.
     * Dispara el Email 3 y deja el turno esperando la decisión del cliente.
     *
     * @throws RecursoNoEncontradoException (404) turno de otro negocio o de otro prestador
     * @throws SolicitudInvalidaException   (400) sin motivo
     * @throws ReglaNegocioException        (422) el turno no está CONFIRMADO
     * @throws ConflictoException           (409) la emergencia ya fue notificada
     */
    @Transactional
    public TurnoResponse cancelarPorEmergencia(UUID turnoId, MotivoCancelacionRequest request) {
        UsuarioAutenticado usuario = authContext.usuarioActual();
        Turno turno = turnoRepository.bloquearDeNegocio(turnoId, authContext.negocioIdActual())
                .filter(t -> t.getEmpleado().getId().equals(usuario.id()))
                .orElseThrow(TurnoService::turnoNoEncontrado);
        CanceladoPor por = usuario.rol() == RolSistema.ADMIN ? CanceladoPor.ADMIN : CanceladoPor.EMPLEADO;
        marcarEmergencia(turno, motivo(request), por);
        return turnoService.aResponse(turno);
    }

    // ------------------------------------------------------------------
    // ADMIN: cualquier turno de su negocio
    // ------------------------------------------------------------------

    /**
     * @throws RecursoNoEncontradoException      (404) turno de otro negocio
     * @throws SolicitudInvalidaException        (400) sin motivo
     * @throws TransicionEstadoInvalidaException (422) EN_CURSO o estado terminal
     */
    @Transactional
    public TurnoResponse cancelarPorAdmin(UUID turnoId, MotivoCancelacionRequest request) {
        String motivo = motivo(request);
        Turno turno = turnoRepository.bloquearDeNegocio(turnoId, authContext.negocioIdActual())
                .orElseThrow(TurnoService::turnoNoEncontrado);
        switch (turno.getEstado()) {
            case PENDIENTE_PAGO -> {
                ReglasTurno.transicionar(turno, EstadoTurno.CANCELADO);
                turno.setCanceladoPor(CanceladoPor.ADMIN);
                turno.setMotivoCancelacion(motivo);
                turno.setReembolsado(false);
                turnoRepository.save(turno);
                log.info("Turno {} PENDIENTE_PAGO cancelado por el admin={}", turno.getCodigoReserva(),
                        authContext.usuarioActual().id());
            }
            case CONFIRMADO -> {
                if (ReglasTurno.esperandoDecisionCliente(turno)) {
                    return reembolsar(turno, "admin (cierre forzado, el cliente no había respondido)");
                }
                marcarEmergencia(turno, motivo, CanceladoPor.ADMIN);
            }
            default -> throw new TransicionEstadoInvalidaException(turno.getEstado(), EstadoTurno.CANCELADO);
        }
        return turnoService.aResponse(turno);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private void marcarEmergencia(Turno turno, String motivo, CanceladoPor por) {
        if (turno.getEstado() != EstadoTurno.CONFIRMADO) {
            throw new ReglaNegocioException(CODIGO_EMERGENCIA_NO_APLICA,
                    "Solo se pueden cancelar por imprevisto turnos confirmados (estado actual: " + turno.getEstado()
                            + ").");
        }
        if (ReglasTurno.esperandoDecisionCliente(turno)) {
            throw new ConflictoException(CODIGO_EMERGENCIA_YA_NOTIFICADA,
                    "La cancelación de este turno ya fue notificada al cliente y espera su decisión.");
        }
        turno.setCanceladoPor(por);
        turno.setMotivoCancelacion(motivo);
        turnoRepository.save(turno);
        notificacionService.enviarCancelacionPorImprevisto(turno);
        log.info("Turno {} cancelado por emergencia ({}) — esperando decisión del cliente", turno.getCodigoReserva(),
                por);
    }

    private TurnoResponse reembolsar(Turno turno, String origen) {
        ReglasTurno.transicionar(turno, EstadoTurno.CANCELADO);
        turno.setReembolsado(true);
        turnoRepository.save(turno);
        log.info("Turno {} CANCELADO con reembolso del 100% (cancelado por {}, decisión: {})", turno.getCodigoReserva(),
                turno.getCanceladoPor(), origen);
        return turnoService.aResponse(turno);
    }

    private Turno bloquearTurnoDelCliente(UUID turnoId) {
        return turnoRepository.bloquearDeCliente(turnoId, authContext.usuarioActual().id())
                .orElseThrow(TurnoService::turnoNoEncontrado);
    }

    private static String motivo(MotivoCancelacionRequest request) {
        String motivo = request == null ? null : Textos.limpiar(request.motivo());
        if (motivo == null) {
            throw new SolicitudInvalidaException(CODIGO_MOTIVO_REQUERIDO, "El motivo de la cancelación es obligatorio.");
        }
        return motivo;
    }
}
