package com.milo.service;

import com.milo.config.ClockConfig;
import com.milo.config.ReservaProperties;
import com.milo.config.security.AuthContext;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.dto.auth.AuthResponse;
import com.milo.dto.auth.EmailNormalizer;
import com.milo.dto.comun.Patrones;
import com.milo.dto.notificacion.NotificacionResponse;
import com.milo.dto.privacidad.DatosPersonalesResponse;
import com.milo.dto.privacidad.ExportacionDatosResponse;
import com.milo.dto.privacidad.ExportacionDatosResponse.VinculoNegocio;
import com.milo.dto.privacidad.RectificacionDatosRequest;
import com.milo.dto.privacidad.RectificacionDatosResponse;
import com.milo.dto.privacidad.SupresionDatosRequest;
import com.milo.dto.privacidad.SupresionDatosResponse;
import com.milo.dto.turno.TurnoResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.EmailYaRegistradoException;
import com.milo.exception.PasswordActualIncorrectaException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.ClienteRepository;
import com.milo.repository.NotificacionSimuladaRepository;
import com.milo.repository.TurnoRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Derechos ARCO del CLIENTE sobre sí mismo (Ley 25.326 arts. 14 y 16, docs/04 §1.5). El
 * titular sale siempre del JWT ({@code sub}); nunca de un parámetro.
 *
 * <h2>Acceso — {@link #exportar()}</h2>
 * Datos de la cuenta (sin {@code passwordHash}), fecha de consentimiento, negocios vinculados
 * (nombre, primer turno y notas internas), turnos de todos los negocios y emails simulados
 * recibidos.
 * <p><b>Decisión — notas internas (decisión del usuario/producto):</b> SÍ se exportan las
 * {@code cliente_negocio.notas_internas} de cada vínculo del titular. El art. 14 de la Ley 25.326
 * da acceso a todos los datos que se tienen del titular, incluidas las anotaciones que cada
 * responsable (el negocio) registró sobre él. Solo se leen los vínculos del cliente del JWT
 * ({@code findVinculosDeCliente}): nunca aparecen notas sobre otros clientes. Notas
 * {@code null} se exportan como {@code null} (clave presente). La supresión las borra
 * ({@code limpiarNotasDeCliente}).
 *
 * <h2>Rectificación — {@link #rectificar(RectificacionDatosRequest)}</h2>
 * Nombre, teléfono, email y/o DNI. El email se normaliza y debe ser único entre owners,
 * usuarios_negocio y clientes. Si cambia el email: se emite un token nuevo y el anterior deja de
 * ser vigente ({@link AuthService#verificarSesionVigente} compara el email del token con el
 * actual), y los emails simulados del cliente pasan al nuevo destinatario para que no pierda su
 * bandeja. El cuerpo de los emails ya enviados no se reescribe (es el registro de lo enviado).
 * <p><b>DNI:</b> misma regla que el registro (7 u 8 dígitos, {@code Patrones.DNI_OPCIONAL});
 * {@code ""} lo quita (dato opcional, minimización). <b>Decisión — sin control de unicidad:</b>
 * V1..V4 no definen ninguna restricción UNIQUE sobre {@code clientes.dni} y el registro tampoco
 * la valida, así que la rectificación no la inventa (un control previo revelaría además si un
 * DNI pertenece a otra cuenta). Si en el futuro se agrega la restricción, la violación cae en
 * el mismo {@code catch} y debe traducirse a {@link ConflictoException}.
 * <p>Valores idénticos a los actuales: 200 con {@code camposModificados} vacío, sin escribir
 * en la BD ni emitir token.
 * <p><b>Reautenticación (cambio de email):</b> el email es la credencial de login, así que su
 * cambio exige {@code passwordActual} (400 {@value #CODIGO_PASSWORD_ACTUAL_REQUERIDA} si falta,
 * 403 {@link PasswordActualIncorrectaException} si no coincide). Se verifica ANTES de consultar si
 * el email nuevo está ocupado: el 409 de "email ya registrado" solo lo ve quien conoce la
 * contraseña de la cuenta (y además está limitado por usuario en {@code SecurityConfig}).
 * Nombre, teléfono y DNI no la piden.
 *
 * <h2>Supresión — {@link #suprimir(SupresionDatosRequest)}</h2>
 * Exige {@code confirmo = true} y {@code passwordActual} correcta (403
 * {@link PasswordActualIncorrectaException}; se verifica antes de evaluar los turnos). Anonimización irreversible exacta de docs/04 y, además:
 * <ul>
 *   <li>Contraseña: se reemplaza por el hash BCrypt de un secreto aleatorio de 256 bits que se
 *       descarta (nadie conoce la preimagen). El login además excluye anonimizados.</li>
 *   <li>Turnos: se conservan con monto, medio de pago y estado (registro contable) asociados al
 *       cliente anonimizado. El nombre del comprobante de transferencia (elegido por el cliente)
 *       se reemplaza por uno neutro.</li>
 *   <li><b>Decisión — motivo de cancelación ({@code turnos.motivo_cancelacion}):</b> se trata
 *       según quién lo redactó (columna {@code cancelado_por}):
 *       <ul>
 *         <li>{@code CLIENTE}: si no es uno de los textos fijos que genera el sistema
 *             ({@link #MOTIVOS_DE_SISTEMA}), lo escribió el titular y puede contener datos
 *             personales: se reemplaza completo por {@value #MOTIVO_SUPRIMIDO}. Los textos fijos se
 *             conservan porque no tienen datos personales y documentan la retención del importe.</li>
 *         <li>{@code EMPLEADO} / {@code ADMIN}: lo redactó el negocio sobre su propio imprevisto y
 *             justifica el reembolso del 100 % (registro contable; además
 *             {@code ck_turnos_motivo_empleado} exige que no quede vacío). No se borra: se le quitan
 *             los identificadores literales del titular (nombre completo, cada parte del nombre de
 *             {@value #LARGO_MINIMO_PARTE_NOMBRE}+ letras, email, teléfono y DNI, sin distinguir
 *             mayúsculas) reemplazándolos por {@value #DATO_SUPRIMIDO}. Es un esfuerzo razonable,
 *             no una garantía: variantes no literales (sin tildes, apodos) no se detectan.</li>
 *         <li>{@code SISTEMA_EXPIRACION}: texto fijo del sistema, se conserva.</li>
 *       </ul></li>
 *   <li>Notificaciones simuladas: <b>se disocian, no se borran</b>. Destinatario = email
 *       anonimizado; cuerpo = texto neutro (el original tenía nombre y datos del turno). Se
 *       conservan tipo, asunto (negocio + servicio), turno y fecha: auditoría de la bandeja del
 *       Owner/Admin y la restricción de un recordatorio de 48 hs por turno.</li>
 *   <li>Cartera: se borran las notas internas de todos sus vínculos; los vínculos se conservan
 *       y el ADMIN ve al cliente como "Usuario Anonimizado".</li>
 *   <li><b>Decisión — turnos activos:</b> la supresión se <b>bloquea</b> (409
 *       {@value #CODIGO_SUPRESION_CON_TURNOS_ACTIVOS}) si hay turnos {@code EN_CURSO} o
 *       {@code CONFIRMADO} que todavía no terminaron (incluye los que esperan su decisión tras
 *       una emergencia). Motivos: cancelarlos automáticamente haría perder el dinero sin una
 *       aceptación expresa de la no devolución; después de anonimizar el cliente ya no puede
 *       reprogramar, cancelar ni recibir el reembolso por emergencia; y el negocio recibiría a un
 *       "Usuario Anonimizado". El cliente lo resuelve con los endpoints de "Mis Turnos". Los
 *       checkouts {@code PENDIENTE_PAGO} (sin dinero involucrado) se cancelan en la misma
 *       operación. Los {@code CONFIRMADO} ya pasados que el negocio no cerró no bloquean: son
 *       historial contable.</li>
 *   <li><b>Decisión — idempotencia:</b> con el token del cliente ya suprimido, el filtro JWT
 *       responde 401 (sesión no vigente) antes de llegar acá. Si dos supresiones concurrentes
 *       pasan el filtro, la segunda espera el {@code FOR UPDATE} del cliente, lo ve anonimizado
 *       y responde 404 (la cuenta ya no existe para su titular), igual que {@code /auth/me}.</li>
 * </ul>
 * Los logs solo registran ids y contadores: nunca email, teléfono ni DNI.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PrivacidadArcoService {

    public static final String CODIGO_CONFIRMACION_SUPRESION = "CONFIRMACION_SUPRESION_REQUERIDA";
    public static final String CODIGO_SUPRESION_CON_TURNOS_ACTIVOS = "SUPRESION_CON_TURNOS_ACTIVOS";
    public static final String CODIGO_PASSWORD_ACTUAL_REQUERIDA = "PASSWORD_ACTUAL_REQUERIDA";

    /** Valores exactos de docs/04 §1.5. */
    public static final String NOMBRE_ANONIMIZADO = CarteraClienteService.NOMBRE_ANONIMIZADO;
    public static final String TELEFONO_ANONIMIZADO = "0000000000";
    public static final String PREFIJO_EMAIL_ANONIMIZADO = "anon_";
    public static final String DOMINIO_EMAIL_ANONIMIZADO = "@milo.local";

    static final String MARCO_LEGAL = "Ley N.º 25.326 de Protección de Datos Personales, art. 14 (derecho de acceso).";
    static final String CUERPO_NOTIFICACION_SUPRIMIDA = "<p>Contenido suprimido: el titular ejerció su derecho de "
            + "supresión (Ley N.º 25.326, art. 16). Se conserva solo el registro de envío.</p>";
    static final List<String> ACLARACIONES = List.of(
            "La contraseña no se exporta: Milo solo guarda un hash irreversible (BCrypt).",
            "Las notas internas de cada negocio vinculado son anotaciones que ese comercio registró sobre vos "
                    + "en su cartera de clientes; el negocio es responsable de su contenido. Podés pedir su "
                    + "rectificación al negocio o su supresión ejerciendo tu derecho de supresión.",
            "Los turnos incluyen monto y medio de pago porque son registros contables; ante una supresión se "
                    + "conservan disociados de tus datos personales.");

    static final String CAMPO_NOMBRE = "nombreCompleto";
    static final String CAMPO_TELEFONO = "telefono";
    static final String CAMPO_EMAIL = "email";
    static final String CAMPO_DNI = "dni";
    public static final String CODIGO_DNI_INVALIDO = "DNI_INVALIDO";
    private static final Pattern DNI_VALIDO = Pattern.compile(Patrones.DNI_OPCIONAL);

    /** Reemplazo del motivo de cancelación escrito por el titular (supresión ARCO). */
    public static final String MOTIVO_SUPRIMIDO = "[suprimido por solicitud ARCO]";
    /** Reemplazo de cada identificador del titular dentro de un motivo redactado por el negocio. */
    public static final String DATO_SUPRIMIDO = "[dato suprimido]";
    /** Partes del nombre más cortas no se buscan sueltas (evita borrar palabras comunes). */
    static final int LARGO_MINIMO_PARTE_NOMBRE = 3;
    /** Motivos fijos que el sistema registra con {@code canceladoPor = CLIENTE}: sin datos personales. */
    static final List<String> MOTIVOS_DE_SISTEMA = List.of(CancelacionService.MOTIVO_CLIENTE_CON_PAGO,
            CancelacionService.MOTIVO_CLIENTE_SIN_PAGO, TurnoService.MOTIVO_EXPIRACION);

    private static final int BYTES_SECRETO_DESCARTABLE = 32;

    private final ClienteRepository clienteRepository;
    private final ClienteNegocioRepository clienteNegocioRepository;
    private final TurnoRepository turnoRepository;
    private final NotificacionSimuladaRepository notificacionRepository;
    private final AuthService authService;
    private final PasswordEncoder passwordEncoder;
    private final ReservaProperties reservaProperties;
    private final AuthContext authContext;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    // ------------------------------------------------------------------
    // Acceso (art. 14)
    // ------------------------------------------------------------------

    /** @throws RecursoNoEncontradoException (404) cuenta inexistente o ya anonimizada */
    @Transactional(readOnly = true)
    public ExportacionDatosResponse exportar() {
        Cliente cliente = clienteRepository.findByIdAndAnonimizadoFalse(clienteIdActual())
                .orElseThrow(PrivacidadArcoService::cuentaNoEncontrada);

        List<VinculoNegocio> vinculos = clienteNegocioRepository.findVinculosDeCliente(cliente.getId()).stream()
                .map(cn -> new VinculoNegocio(cn.getNegocio().getId(), cn.getNegocio().getNombre(),
                        cn.getPrimerTurnoAt(), cn.getNotasInternas()))
                .toList();
        Instant ahora = clock.instant();
        List<TurnoResponse> turnos = turnoRepository.findDeCliente(cliente.getId()).stream()
                .map(t -> TurnoMapper.aResponse(t, ahora, reservaProperties.politicaReprogramacion(),
                        TurnoMapper.Vista.TITULAR))
                .toList();
        List<NotificacionResponse> notificaciones = notificacionRepository
                .findRecibidasPorCliente(cliente.getId(), EmailNormalizer.normalizar(cliente.getEmail())).stream()
                .map(NotificacionSimuladaService::aResponse)
                .toList();

        log.info("ARCO acceso: exportación de datos cliente={} turnos={} notificaciones={}", cliente.getId(),
                turnos.size(), notificaciones.size());
        return new ExportacionDatosResponse(OffsetDateTime.now(clock), MARCO_LEGAL, datosPersonales(cliente),
                vinculos, turnos, notificaciones, ACLARACIONES);
    }

    // ------------------------------------------------------------------
    // Rectificación / actualización (art. 16)
    // ------------------------------------------------------------------

    /**
     * @throws RecursoNoEncontradoException (404) cuenta inexistente o ya anonimizada
     * @throws SolicitudInvalidaException        (400) ningún dato informado, DNI con formato inválido
     *                                           ({@value #CODIGO_DNI_INVALIDO}) o cambio de email sin
     *                                           {@code passwordActual} ({@value #CODIGO_PASSWORD_ACTUAL_REQUERIDA})
     * @throws PasswordActualIncorrectaException (403) cambio de email con {@code passwordActual} incorrecta
     * @throws EmailYaRegistradoException        (409) el email nuevo pertenece a otra cuenta
     */
    @Transactional
    public RectificacionDatosResponse rectificar(RectificacionDatosRequest request) {
        if (request == null || !request.isAlgunDatoInformado()) {
            throw new SolicitudInvalidaException("RECTIFICACION_VACIA",
                    "Indicá al menos un dato a rectificar (nombreCompleto, telefono, email o dni).");
        }
        Cliente cliente = bloquearClienteVigente();
        List<String> modificados = new ArrayList<>();

        String nombre = Textos.limpiar(request.nombreCompleto());
        if (nombre != null && !nombre.equals(cliente.getNombreCompleto())) {
            cliente.setNombreCompleto(nombre);
            modificados.add(CAMPO_NOMBRE);
        }
        String telefono = Textos.limpiar(request.telefono());
        if (telefono != null && !telefono.equals(cliente.getTelefono())) {
            cliente.setTelefono(telefono);
            modificados.add(CAMPO_TELEFONO);
        }
        if (request.dni() != null) {
            // "" (o solo espacios) = quitar el DNI opcional. La regla del DTO se repite acá como
            // defensa en profundidad (el servicio no depende de que el llamador haya validado).
            String dni = Textos.limpiar(request.dni());
            if (dni != null && !DNI_VALIDO.matcher(dni).matches()) {
                throw new SolicitudInvalidaException(CODIGO_DNI_INVALIDO, Patrones.MSG_DNI);
            }
            if (!Objects.equals(dni, cliente.getDni())) {
                cliente.setDni(dni);
                modificados.add(CAMPO_DNI);
            }
        }
        String emailAnterior = EmailNormalizer.normalizar(cliente.getEmail());
        String emailNuevo = EmailNormalizer.normalizar(Textos.limpiar(request.email()));
        boolean emailModificado = emailNuevo != null && !emailNuevo.equals(emailAnterior);
        if (emailModificado) {
            verificarPasswordActual(cliente, request.passwordActual());
            if (authService.emailRegistrado(emailNuevo)) {
                throw new EmailYaRegistradoException();
            }
            cliente.setEmail(emailNuevo);
            modificados.add(CAMPO_EMAIL);
        }

        if (!modificados.isEmpty()) {
            try {
                cliente = clienteRepository.saveAndFlush(cliente);
            } catch (DataIntegrityViolationException ex) {
                // Carrera entre el control previo y el UPDATE: uk_clientes_email_lower (V4). Es la
                // única restricción de unicidad de clientes: sin cambio de email no se reinterpreta.
                if (emailModificado) {
                    throw new EmailYaRegistradoException();
                }
                throw ex;
            }
        }
        AuthResponse nuevaSesion = null;
        int reasignadas = 0;
        if (emailModificado) {
            reasignadas = notificacionRepository.reasignarDestinatario(cliente.getId(), emailAnterior, emailNuevo);
            nuevaSesion = authService.emitirTokenCliente(cliente);
        }
        log.info("ARCO rectificación cliente={} campos={} notificacionesReasignadas={}", cliente.getId(), modificados,
                reasignadas);
        return new RectificacionDatosResponse(datosPersonales(cliente), List.copyOf(modificados), emailModificado,
                nuevaSesion);
    }

    // ------------------------------------------------------------------
    // Supresión (art. 16)
    // ------------------------------------------------------------------

    /**
     * Anonimización irreversible del cliente autenticado.
     *
     * @throws SolicitudInvalidaException        (400) sin {@code confirmo = true} o sin {@code passwordActual}
     * @throws RecursoNoEncontradoException      (404) cuenta inexistente o ya anonimizada
     * @throws PasswordActualIncorrectaException (403) {@code passwordActual} incorrecta
     * @throws ConflictoException           (409) {@value #CODIGO_SUPRESION_CON_TURNOS_ACTIVOS}:
     *                                      turnos en curso o confirmados que aún no terminaron
     */
    @Transactional
    public SupresionDatosResponse suprimir(SupresionDatosRequest request) {
        if (request == null || !Boolean.TRUE.equals(request.confirmo())) {
            throw new SolicitudInvalidaException(CODIGO_CONFIRMACION_SUPRESION,
                    "Debés confirmar expresamente la supresión irreversible de tus datos (confirmo = true).");
        }
        Cliente cliente = bloquearClienteVigente();
        verificarPasswordActual(cliente, request.passwordActual());
        OffsetDateTime ahora = OffsetDateTime.now(clock);

        // 1. Turnos no terminales: se decide todo antes de modificar nada.
        List<Turno> noTerminales = turnoRepository.bloquearNoTerminalesDeCliente(cliente.getId());
        List<String> bloqueantes = noTerminales.stream()
                .filter(t -> bloqueaSupresion(t, ahora.toInstant()))
                .map(Turno::getCodigoReserva)
                .sorted()
                .toList();
        if (!bloqueantes.isEmpty()) {
            throw new ConflictoException(CODIGO_SUPRESION_CON_TURNOS_ACTIVOS,
                    "No podemos suprimir tus datos mientras tengas turnos en curso o próximos (" + String.join(", ",
                            bloqueantes) + "). Cancelalos o reprogramalos desde \"Mis Turnos\", o esperá a que "
                            + "finalicen, y volvé a intentarlo.");
        }
        List<Turno> checkouts = noTerminales.stream()
                .filter(t -> t.getEstado() == EstadoTurno.PENDIENTE_PAGO)
                .toList();
        checkouts.forEach(t -> cancelarCheckout(t, ahora));
        if (!checkouts.isEmpty()) {
            turnoRepository.saveAll(checkouts);
        }

        // 2. Anonimización del titular (docs/04 §1.5) + contraseña inutilizable.
        List<String> identificadores = identificadoresPersonales(cliente);
        String emailAnterior = EmailNormalizer.normalizar(cliente.getEmail());
        String emailAnonimo = PREFIJO_EMAIL_ANONIMIZADO + UUID.randomUUID() + DOMINIO_EMAIL_ANONIMIZADO;
        cliente.setNombreCompleto(NOMBRE_ANONIMIZADO);
        cliente.setEmail(emailAnonimo);
        cliente.setTelefono(TELEFONO_ANONIMIZADO);
        cliente.setDni(null);
        cliente.setAnonimizado(true);
        cliente.setPasswordHash(passwordEncoder.encode(secretoDescartable()));
        clienteRepository.saveAndFlush(cliente);

        // 3. Datos personales derivados. Primero los cambios en memoria (motivos del negocio) y
        //    después los bulk updates: estos hacen flush previo, así ninguna entidad gestionada
        //    queda sucia con valores anteriores a una actualización masiva.
        int motivosNegocio = disociarMotivosDelNegocio(cliente.getId(), identificadores);
        int motivosCliente = turnoRepository.disociarMotivosEscritosPorCliente(cliente.getId(), MOTIVO_SUPRIMIDO,
                MOTIVOS_DE_SISTEMA);
        int comprobantes = turnoRepository.disociarComprobantesDeCliente(cliente.getId(),
                PagoSimuladoService.PREFIJO_COMPROBANTE);
        int notificaciones = notificacionRepository.disociarDeCliente(cliente.getId(), emailAnterior, emailAnonimo,
                CUERPO_NOTIFICACION_SUPRIMIDA);
        int vinculos = clienteNegocioRepository.limpiarNotasDeCliente(cliente.getId());
        long turnosConservados = turnoRepository.countByClienteId(cliente.getId());

        log.info("ARCO supresión ejecutada cliente={} turnosConservados={} checkoutsCancelados={} "
                        + "comprobantesDisociados={} motivosClienteSuprimidos={} motivosNegocioDepurados={} "
                        + "notificacionesDisociadas={} vinculosConservados={}",
                cliente.getId(), turnosConservados, checkouts.size(), comprobantes, motivosCliente, motivosNegocio,
                notificaciones, vinculos);
        return new SupresionDatosResponse(ahora, turnosConservados, checkouts.size(), notificaciones, vinculos,
                "Tus datos personales fueron anonimizados de forma irreversible. Se conservan únicamente los "
                        + "registros contables de tus turnos, disociados de tu identidad. Tu sesión quedó cerrada.");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * {@code EN_CURSO} siempre bloquea; {@code CONFIRMADO} bloquea mientras no haya terminado
     * (incluye "esperando decisión del cliente"). {@code PENDIENTE_PAGO} no bloquea (se cancela).
     */
    static boolean bloqueaSupresion(Turno turno, Instant ahora) {
        return switch (turno.getEstado()) {
            case EN_CURSO -> true;
            case CONFIRMADO -> fin(turno).isAfter(ahora);
            default -> false;
        };
    }

    private static Instant fin(Turno turno) {
        return turno.getFecha().atTime(turno.getHoraFin()).atZone(ClockConfig.ZONA_ARGENTINA).toInstant();
    }

    /**
     * Quita los identificadores del titular de los motivos redactados por el negocio
     * (EMPLEADO / ADMIN) sin vaciarlos. Solo guarda los turnos cuyo texto cambió.
     *
     * @return cantidad de turnos modificados
     */
    private int disociarMotivosDelNegocio(UUID clienteId, List<String> identificadores) {
        List<Turno> modificados = turnoRepository.findConMotivoDelNegocioDeCliente(clienteId).stream()
                .filter(t -> {
                    String depurado = suprimirIdentificadores(t.getMotivoCancelacion(), identificadores);
                    if (depurado.equals(t.getMotivoCancelacion())) {
                        return false;
                    }
                    t.setMotivoCancelacion(depurado);
                    return true;
                })
                .toList();
        if (!modificados.isEmpty()) {
            turnoRepository.saveAll(modificados);
        }
        return modificados.size();
    }

    /**
     * Identificadores literales del titular en el orden en que se reemplazan: primero los
     * estructurados (email, teléfono, DNI) para que una parte del nombre no rompa un email que la
     * contiene ("juan.perez@..." dejaría de coincidir si antes se reemplaza "Juan"); después el
     * nombre completo y, al final, sus partes de {@value #LARGO_MINIMO_PARTE_NOMBRE}+ caracteres
     * de la más larga a la más corta.
     */
    static List<String> identificadoresPersonales(Cliente cliente) {
        Set<String> ids = new LinkedHashSet<>();
        Stream.of(cliente.getEmail(), cliente.getTelefono(), cliente.getDni())
                .map(Textos::limpiar)
                .filter(Objects::nonNull)
                .forEach(ids::add);
        String nombre = Textos.limpiar(cliente.getNombreCompleto());
        if (nombre != null) {
            ids.add(nombre);
            Arrays.stream(nombre.split("\\s+"))
                    .filter(parte -> parte.codePointCount(0, parte.length()) >= LARGO_MINIMO_PARTE_NOMBRE)
                    .sorted(Comparator.comparingInt(String::length).reversed())
                    .forEach(ids::add);
        }
        return List.copyOf(ids);
    }

    /**
     * Reemplaza cada aparición de los identificadores (sin distinguir mayúsculas, como palabra
     * completa: no puede estar pegada a otra letra o dígito) por {@value #DATO_SUPRIMIDO}.
     */
    static String suprimirIdentificadores(String texto, List<String> identificadores) {
        if (texto == null) {
            return null;
        }
        String resultado = texto;
        for (String id : identificadores) {
            Pattern patron = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(id) + "(?![\\p{L}\\p{N}])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            resultado = patron.matcher(resultado).replaceAll(Matcher.quoteReplacement(DATO_SUPRIMIDO));
        }
        return resultado;
    }

    /** Checkout sin pago: mismo resultado que el abandono por el cliente o la expiración del sistema. */
    private static void cancelarCheckout(Turno turno, OffsetDateTime ahora) {
        boolean vigente = ReglasTurno.bloqueoVigente(turno, ahora);
        ReglasTurno.transicionar(turno, EstadoTurno.CANCELADO);
        turno.setCanceladoPor(vigente ? CanceladoPor.CLIENTE : CanceladoPor.SISTEMA_EXPIRACION);
        turno.setMotivoCancelacion(vigente ? CancelacionService.MOTIVO_CLIENTE_SIN_PAGO : TurnoService.MOTIVO_EXPIRACION);
        turno.setReembolsado(false);
    }

    /**
     * Reautenticación con BCrypt contra el hash de la cuenta. La contraseña nunca se loguea ni se
     * incluye en mensajes.
     *
     * @throws SolicitudInvalidaException        (400) {@value #CODIGO_PASSWORD_ACTUAL_REQUERIDA}
     * @throws PasswordActualIncorrectaException (403) no coincide
     */
    private void verificarPasswordActual(Cliente cliente, String passwordActual) {
        if (passwordActual == null || passwordActual.isBlank()) {
            throw new SolicitudInvalidaException(CODIGO_PASSWORD_ACTUAL_REQUERIDA,
                    "Ingresá tu contraseña actual para confirmar esta operación.");
        }
        if (cliente.getPasswordHash() == null || !passwordEncoder.matches(passwordActual, cliente.getPasswordHash())) {
            log.info("ARCO: contraseña actual incorrecta cliente={}", cliente.getId());
            throw new PasswordActualIncorrectaException();
        }
    }

    private Cliente bloquearClienteVigente() {
        return clienteRepository.bloquearPorId(clienteIdActual())
                .filter(c -> !c.isAnonimizado())
                .orElseThrow(PrivacidadArcoService::cuentaNoEncontrada);
    }

    private UUID clienteIdActual() {
        return Objects.requireNonNull(authContext.usuarioActual().id(), "id");
    }

    private String secretoDescartable() {
        byte[] bytes = new byte[BYTES_SECRETO_DESCARTABLE];
        secureRandom.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    static DatosPersonalesResponse datosPersonales(Cliente c) {
        return new DatosPersonalesResponse(c.getId(), c.getNombreCompleto(), c.getEmail(), c.getTelefono(), c.getDni(),
                c.isAceptoLey25326(), c.getFechaConsentimiento(), c.getCreatedAt());
    }

    private static RecursoNoEncontradoException cuentaNoEncontrada() {
        return new RecursoNoEncontradoException("Cuenta no encontrada.");
    }
}
