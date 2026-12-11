package com.milo.service;

import com.milo.config.ClockConfig;
import com.milo.config.security.AuthContext;
import com.milo.domain.entity.ClienteNegocio;
import com.milo.domain.entity.ClienteNegocioId;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import com.milo.dto.pago.ComprobanteTransferenciaRequest;
import com.milo.dto.pago.DatosTransferenciaResponse;
import com.milo.dto.pago.PagoMercadoPagoRequest;
import com.milo.dto.pago.PagoResponse;
import com.milo.dto.pago.ResultadoPagoSimulado;
import com.milo.exception.BloqueoExpiradoException;
import com.milo.exception.ConflictoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.TurnoRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pagos simulados (docs/03 §1), solo para el CLIENTE dueño del turno (un turno ajeno responde
 * 404).
 *
 * <ul>
 *   <li>Solo sobre {@code PENDIENTE_PAGO} con bloqueo vigente ({@code bloqueoExpiraEn >= now});
 *       vencido → {@link BloqueoExpiradoException} (422), lo libera el scheduler.</li>
 *   <li>Aprobado (MP {@code APROBADO} o comprobante de transferencia): {@code CONFIRMADO}
 *       directo + {@code metodoPago} + vínculo {@code cliente_negocio} si no existía + Email 1.</li>
 *   <li>MP {@code RECHAZADO}: el turno sigue {@code PENDIENTE_PAGO} y se puede reintentar
 *       mientras dure el bloqueo.</li>
 *   <li>Datos de transferencia (CBU / alias del negocio): solo para el titular de un checkout
 *       abierto, con las mismas reglas; sin CBU ni alias → 409
 *       {@code TRANSFERENCIA_NO_DISPONIBLE}.</li>
 * </ul>
 * El turno se toma con {@code SELECT ... FOR UPDATE} para no competir con el scheduler de
 * expiración ni con un doble clic de pago.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PagoSimuladoService {

    public static final String CODIGO_TURNO_NO_PENDIENTE_PAGO = "TURNO_NO_PENDIENTE_PAGO";
    public static final String CODIGO_COMPROBANTE_INVALIDO = "COMPROBANTE_INVALIDO";
    public static final String CODIGO_TRANSFERENCIA_NO_DISPONIBLE = "TRANSFERENCIA_NO_DISPONIBLE";
    public static final String PREFIJO_COMPROBANTE = "simulado://comprobantes/";

    static final Set<String> EXTENSIONES_PERMITIDAS = Set.of("pdf", "jpg", "jpeg", "png");
    static final Set<String> TIPOS_PERMITIDOS = Set.of("application/pdf", "image/jpeg", "image/jpg", "image/png");
    private static final Pattern CARACTERES_NO_SEGUROS = Pattern.compile("[^A-Za-z0-9._-]");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    static final int MAX_NOMBRE_ARCHIVO = 120;

    private final TurnoRepository turnoRepository;
    private final ClienteNegocioRepository clienteNegocioRepository;
    private final TurnoService turnoService;
    private final NotificacionSimuladaService notificacionService;
    private final AuthContext authContext;
    private final Clock clock;

    /**
     * Mercado Pago simulado.
     *
     * @throws RecursoNoEncontradoException (404) turno inexistente o de otro cliente
     * @throws ReglaNegocioException        (422) turno no pendiente de pago o negocio deshabilitado
     * @throws BloqueoExpiradoException     (422) bloqueo de 15 min vencido
     */
    @Transactional
    public PagoResponse pagarConMercadoPago(PagoMercadoPagoRequest request) {
        Turno turno = tomarTurnoPagable(request.turnoId());
        if (request.resultado() == ResultadoPagoSimulado.RECHAZADO) {
            log.info("Pago MP RECHAZADO turno={} (sigue PENDIENTE_PAGO)", turno.getCodigoReserva());
            return new PagoResponse(ResultadoPagoSimulado.RECHAZADO,
                    "Mercado Pago rechazó el pago. Podés reintentar hasta las "
                            + turno.getBloqueoExpiraEn().atZoneSameInstant(ClockConfig.ZONA_ARGENTINA).format(HORA)
                            + " hs, mientras el horario siga reservado.",
                    turnoService.aResponse(turno));
        }
        confirmar(turno, MetodoPago.MERCADO_PAGO, null);
        return new PagoResponse(ResultadoPagoSimulado.APROBADO,
                "Pago acreditado. Tu turno está confirmado y te enviamos el email de confirmación.",
                turnoService.aResponse(turno));
    }

    /**
     * Comprobante de transferencia simulado: guarda solo el nombre del archivo como
     * {@code comprobanteUrl} ({@code simulado://comprobantes/<codigo>/<archivo>}) y confirma.
     *
     * @throws SolicitudInvalidaException (400) archivo con extensión o tipo de contenido no permitido
     * @throws ConflictoException         (409, {@value #CODIGO_TRANSFERENCIA_NO_DISPONIBLE}) el negocio
     *                                    no tiene CBU ni alias
     * @see #pagarConMercadoPago(PagoMercadoPagoRequest) mismas reglas de turno y bloqueo
     */
    @Transactional
    public PagoResponse registrarComprobanteTransferencia(ComprobanteTransferenciaRequest request) {
        String nombre = validarArchivo(request.nombreArchivo(), request.tipoContenido());
        Turno turno = tomarTurnoPagable(request.turnoId());
        exigirCuentaParaTransferencias(turno.getNegocio());
        confirmar(turno, MetodoPago.TRANSFERENCIA, PREFIJO_COMPROBANTE + turno.getCodigoReserva() + "/" + nombre);
        return new PagoResponse(ResultadoPagoSimulado.APROBADO,
                "Comprobante recibido. Tu turno está confirmado y te enviamos el email de confirmación.",
                turnoService.aResponse(turno));
    }

    /**
     * Datos de la cuenta del negocio para pagar el turno por transferencia (CBU, alias, nombre
     * del negocio y monto). Solo lectura: no modifica el turno ni extiende el bloqueo. El portal
     * público no expone estos datos; acá se entregan únicamente al titular de un checkout
     * abierto.
     *
     * @throws RecursoNoEncontradoException (404) turno inexistente o de otro cliente
     * @throws ReglaNegocioException        (422) turno no pendiente de pago o negocio deshabilitado
     * @throws BloqueoExpiradoException     (422) bloqueo de 15 min vencido
     * @throws ConflictoException           (409, {@value #CODIGO_TRANSFERENCIA_NO_DISPONIBLE}) el
     *                                      negocio no tiene CBU ni alias: solo puede cobrar con
     *                                      Mercado Pago
     */
    @Transactional(readOnly = true)
    public DatosTransferenciaResponse datosTransferencia(UUID turnoId) {
        UUID clienteId = authContext.usuarioActual().id();
        Turno turno = turnoRepository.findConDetalleByIdAndClienteId(turnoId, clienteId)
                .orElseThrow(TurnoService::turnoNoEncontrado);
        validarPagable(turno);
        Negocio negocio = turno.getNegocio();
        exigirCuentaParaTransferencias(negocio);
        return new DatosTransferenciaResponse(turno.getId(), turno.getCodigoReserva(), negocio.getNombre(),
                Textos.limpiar(negocio.getCbu()), Textos.limpiar(negocio.getCbuAlias()),
                turno.getMontoArs(), turno.getBloqueoExpiraEn());
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Turno tomarTurnoPagable(UUID turnoId) {
        UUID clienteId = authContext.usuarioActual().id();
        Turno turno = turnoRepository.bloquearDeCliente(turnoId, clienteId).orElseThrow(TurnoService::turnoNoEncontrado);
        validarPagable(turno);
        return turno;
    }

    /** Sin CBU ni alias el negocio solo cobra con Mercado Pago: 409 {@value #CODIGO_TRANSFERENCIA_NO_DISPONIBLE}. */
    private static void exigirCuentaParaTransferencias(Negocio negocio) {
        if (Textos.limpiar(negocio.getCbu()) == null && Textos.limpiar(negocio.getCbuAlias()) == null) {
            throw new ConflictoException(CODIGO_TRANSFERENCIA_NO_DISPONIBLE,
                    "Este negocio no tiene datos para transferencias. Pagá con Mercado Pago.");
        }
    }

    /** Reglas comunes a pagar y a consultar los datos de pago (mismos códigos de error). */
    private void validarPagable(Turno turno) {
        if (turno.getEstado() != EstadoTurno.PENDIENTE_PAGO) {
            throw new ReglaNegocioException(CODIGO_TURNO_NO_PENDIENTE_PAGO,
                    "El turno no está pendiente de pago (estado actual: " + turno.getEstado() + ").");
        }
        if (!ReglasTurno.bloqueoVigente(turno, OffsetDateTime.now(clock))) {
            log.info("Pago rechazado por bloqueo vencido turno={} venció {}", turno.getCodigoReserva(),
                    turno.getBloqueoExpiraEn());
            throw new BloqueoExpiradoException();
        }
        TurnoService.validarNegocioOperativo(turno.getNegocio());
    }

    private void confirmar(Turno turno, MetodoPago metodo, String comprobanteUrl) {
        ReglasTurno.transicionar(turno, EstadoTurno.CONFIRMADO);
        turno.setMetodoPago(metodo);
        turno.setComprobanteUrl(comprobanteUrl);
        turnoRepository.save(turno);
        vincularClienteSiNoExiste(turno);
        notificacionService.enviarConfirmacion(turno);
        log.info("Pago {} acreditado turno={} → CONFIRMADO", metodo, turno.getCodigoReserva());
    }

    /** Cartera del ADMIN: el vínculo nace con el primer turno confirmado en el negocio. */
    private void vincularClienteSiNoExiste(Turno turno) {
        ClienteNegocioId id = new ClienteNegocioId(turno.getCliente().getId(), turno.getNegocio().getId());
        if (!clienteNegocioRepository.existsById(id)) {
            clienteNegocioRepository.save(new ClienteNegocio(turno.getCliente(), turno.getNegocio(),
                    OffsetDateTime.now(clock)));
            log.info("Cliente {} vinculado a la cartera del negocio {}", id.getClienteId(), id.getNegocioId());
        }
    }

    /**
     * Valida extensión y tipo de contenido y devuelve un nombre de archivo seguro (sin rutas
     * ni caracteres especiales). No se almacena el contenido del archivo.
     */
    static String validarArchivo(String nombreArchivo, String tipoContenido) {
        String nombre = Textos.limpiar(nombreArchivo);
        if (nombre == null) {
            throw new SolicitudInvalidaException(CODIGO_COMPROBANTE_INVALIDO, "Adjuntá el comprobante de la transferencia.");
        }
        nombre = nombre.replace('\\', '/');
        nombre = nombre.substring(nombre.lastIndexOf('/') + 1);
        int punto = nombre.lastIndexOf('.');
        String extension = punto >= 0 ? nombre.substring(punto + 1).toLowerCase(Locale.ROOT) : "";
        if (!EXTENSIONES_PERMITIDAS.contains(extension)) {
            throw new SolicitudInvalidaException(CODIGO_COMPROBANTE_INVALIDO,
                    "El comprobante debe ser un archivo .pdf, .jpg, .jpeg o .png.");
        }
        String tipo = Textos.limpiar(tipoContenido);
        if (tipo != null && !TIPOS_PERMITIDOS.contains(tipo.toLowerCase(Locale.ROOT))) {
            throw new SolicitudInvalidaException(CODIGO_COMPROBANTE_INVALIDO,
                    "Tipo de archivo no permitido: solo PDF, JPG o PNG.");
        }
        String seguro = CARACTERES_NO_SEGUROS.matcher(nombre).replaceAll("_");
        if (seguro.length() > MAX_NOMBRE_ARCHIVO) {
            seguro = seguro.substring(seguro.length() - MAX_NOMBRE_ARCHIVO);
        }
        return seguro;
    }
}
