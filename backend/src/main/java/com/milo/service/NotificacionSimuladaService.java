package com.milo.service;

import com.milo.config.ReservaProperties;
import com.milo.config.security.AuthContext;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.NotificacionSimulada;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.RolSistema;
import com.milo.domain.enums.TipoNotificacion;
import com.milo.dto.auth.EmailNormalizer;
import com.milo.dto.comun.PaginaResponse;
import com.milo.dto.notificacion.AccionNotificacion;
import com.milo.dto.notificacion.NotificacionResponse;
import com.milo.exception.AccesoDenegadoException;
import com.milo.repository.NotificacionSimuladaRepository;
import com.milo.repository.TurnoRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Emails simulados del MVP (docs/03 §3): arma asunto, cuerpo HTML y botones de los tres
 * emails y los entrega por el {@link NotificacionProvider} (hoy, la bandeja persistida en
 * {@code notificaciones_simuladas}). También expone la bandeja por rol.
 *
 * <ul>
 *   <li>Email 1 — {@link #enviarConfirmacion}: tras acreditarse el pago (o al nacer
 *       CONFIRMADO un turno reprogramado / manual).</li>
 *   <li>Email 2 — {@link #registrarRecordatorio48hs}: a lo sumo uno por turno.</li>
 *   <li>Email 3 — {@link #enviarCancelacionPorImprevisto}: cancelación por emergencia del
 *       prestador.</li>
 * </ul>
 * Todos los datos dinámicos se escapan con {@link FormatoTexto#html(String)}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificacionSimuladaService {

    public static final int TAMANIO_PAGINA_DEFECTO = 20;
    public static final int TAMANIO_PAGINA_MAXIMO = 100;

    static final String RUTA_MIS_TURNOS = "/mis-turnos/";
    static final String API_MIS_TURNOS = "/api/v1/clientes/me/turnos/";
    static final String ADVERTENCIA_NO_REEMBOLSO =
            "Si cancelás este turno sin reprogramar, no se te devolverá el dinero abonado.";

    private final NotificacionProvider notificacionProvider;
    private final NotificacionSimuladaRepository notificacionRepository;
    private final TurnoRepository turnoRepository;
    private final ReservaProperties reservaProperties;
    private final AuthContext authContext;

    // ------------------------------------------------------------------
    // Email 1 — Confirmación
    // ------------------------------------------------------------------

    /** Email 1. Requiere el turno con negocio, cliente, empleado y servicio accesibles. */
    @Transactional
    public void enviarConfirmacion(Turno turno) {
        Negocio negocio = turno.getNegocio();
        String asunto = "Confirmación de tu turno en " + negocio.getNombre() + " — " + turno.getServicio().getNombre();
        String cuerpo = encabezado("¡Tu turno está confirmado!")
                + parrafo("Hola " + FormatoTexto.html(turno.getCliente().getNombreCompleto())
                        + ", tu pago fue acreditado y tu turno quedó confirmado.")
                + tabla(
                        fila("Código de reserva", turno.getCodigoReserva()),
                        fila("Servicio", turno.getServicio().getNombre()),
                        fila("Monto abonado", FormatoTexto.ars(turno.getMontoArs())),
                        fila("Medio de pago", FormatoTexto.medioDePago(turno.getMetodoPago())),
                        fila("Fecha", FormatoTexto.fechaLarga(turno.getFecha())),
                        fila("Hora", FormatoTexto.hora(turno.getHoraInicio())),
                        fila("Profesional", turno.getEmpleado().getNombreCompleto()),
                        fila("Dirección del local", turno.getLugar()))
                + parrafo("<strong>Política de cancelación:</strong> " + FormatoTexto.html(clausulaPolitica()))
                + pie();
        List<AccionNotificacion> acciones = List.of(
                new AccionNotificacion(AccionNotificacion.VER_TURNO, "Ver mi turno", turno.getId(),
                        RUTA_MIS_TURNOS + turno.getId(), "GET", API_MIS_TURNOS + turno.getId(), null));
        enviar(turno, TipoNotificacion.CONFIRMACION_TURNO, asunto, cuerpo, acciones);
    }

    // ------------------------------------------------------------------
    // Email 2 — Recordatorio 48 hs
    // ------------------------------------------------------------------

    /**
     * Genera el recordatorio de 48 hs de un turno en una transacción PROPIA, para que una
     * violación del índice único ({@code uk_notificaciones_recordatorio_48hs}) no aborte la
     * pasada completa del scheduler: el llamador captura la
     * {@link org.springframework.dao.DataIntegrityViolationException} y sigue.
     *
     * @return {@code false} si el turno ya no aplica (no CONFIRMADO, cancelado por emergencia,
     *         inexistente) o si ya tenía su recordatorio
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean registrarRecordatorio48hs(UUID turnoId) {
        Turno turno = turnoRepository.findConDetalleById(turnoId).orElse(null);
        if (turno == null || turno.getEstado() != EstadoTurno.CONFIRMADO || ReglasTurno.esperandoDecisionCliente(turno)) {
            return false;
        }
        if (notificacionRepository.existsByTurnoIdAndTipoEvento(turnoId, TipoNotificacion.RECORDATORIO_48HS)) {
            return false;
        }
        enviarRecordatorio(turno);
        return true;
    }

    private void enviarRecordatorio(Turno turno) {
        Negocio negocio = turno.getNegocio();
        String asunto = "Recordatorio: Tu turno en " + negocio.getNombre() + " es en 48 horas";
        String cuerpo = encabezado("Te esperamos en " + FormatoTexto.html(negocio.getNombre()))
                + parrafo("Hola " + FormatoTexto.html(turno.getCliente().getNombreCompleto())
                        + ", te recordamos los datos de tu turno.")
                + tabla(
                        fila("Código de reserva", turno.getCodigoReserva()),
                        fila("Servicio", turno.getServicio().getNombre()),
                        fila("Fecha", FormatoTexto.fechaLarga(turno.getFecha())),
                        fila("Hora", FormatoTexto.hora(turno.getHoraInicio())),
                        fila("Profesional", turno.getEmpleado().getNombreCompleto()),
                        fila("Dirección del local", turno.getLugar()))
                + parrafo("¿No podés asistir? Todavía estás a tiempo de reprogramar sin costo.")
                + parrafo("<strong style=\"color:#EF4444\">" + FormatoTexto.html(ADVERTENCIA_NO_REEMBOLSO) + "</strong>")
                + pie();
        List<AccionNotificacion> acciones = List.of(
                new AccionNotificacion(AccionNotificacion.REPROGRAMAR_TURNO, "Reprogramar Turno", turno.getId(),
                        RUTA_MIS_TURNOS + turno.getId() + "/reprogramar", "POST",
                        API_MIS_TURNOS + turno.getId() + "/reprogramar", null),
                new AccionNotificacion(AccionNotificacion.CANCELAR_TURNO, "Cancelar Turno", turno.getId(),
                        RUTA_MIS_TURNOS + turno.getId() + "/cancelar", "POST",
                        API_MIS_TURNOS + turno.getId() + "/cancelar", ADVERTENCIA_NO_REEMBOLSO));
        enviar(turno, TipoNotificacion.RECORDATORIO_48HS, asunto, cuerpo, acciones);
    }

    // ------------------------------------------------------------------
    // Email 3 — Cancelación por imprevisto del prestador
    // ------------------------------------------------------------------

    /** Email 3. El turno debe tener {@code motivoCancelacion} cargado. */
    @Transactional
    public void enviarCancelacionPorImprevisto(Turno turno) {
        Negocio negocio = turno.getNegocio();
        String asunto = "Aviso importante sobre tu turno en " + negocio.getNombre();
        String cuerpo = encabezado("Tuvimos un imprevisto con tu turno")
                + parrafo("Hola " + FormatoTexto.html(turno.getCliente().getNombreCompleto())
                        + ", lamentamos informarte que tu turno no podrá realizarse en el horario reservado.")
                + parrafo("<strong>Motivo:</strong> " + FormatoTexto.html(turno.getMotivoCancelacion()))
                + tabla(
                        fila("Código de reserva", turno.getCodigoReserva()),
                        fila("Servicio", turno.getServicio().getNombre()),
                        fila("Fecha", FormatoTexto.fechaLarga(turno.getFecha())),
                        fila("Hora", FormatoTexto.hora(turno.getHoraInicio())),
                        fila("Profesional", turno.getEmpleado().getNombreCompleto()),
                        fila("Dirección del local", turno.getLugar()),
                        fila("Monto abonado", FormatoTexto.ars(turno.getMontoArs())))
                + parrafo("Podés elegir otro horario sin ningún costo o cancelar el turno y recibir el reembolso "
                        + "del 100% de lo abonado (" + FormatoTexto.html(FormatoTexto.ars(turno.getMontoArs())) + ").")
                + pie();
        List<AccionNotificacion> acciones = List.of(
                new AccionNotificacion(AccionNotificacion.REPROGRAMAR_SIN_CARGO, "Reprogramar sin cargo",
                        turno.getId(), RUTA_MIS_TURNOS + turno.getId() + "/reprogramar", "POST",
                        API_MIS_TURNOS + turno.getId() + "/reprogramar", null),
                new AccionNotificacion(AccionNotificacion.CANCELAR_CON_REEMBOLSO,
                        "Cancelar y recibir reembolso del 100%", turno.getId(),
                        RUTA_MIS_TURNOS + turno.getId() + "/cancelar-con-reembolso", "POST",
                        API_MIS_TURNOS + turno.getId() + "/cancelar-con-reembolso", null));
        enviar(turno, TipoNotificacion.CANCELACION_EMPLEADO, asunto, cuerpo, acciones);
    }

    // ------------------------------------------------------------------
    // Bandeja por rol
    // ------------------------------------------------------------------

    /**
     * Bandeja de emails simulados, más recientes primero. CLIENTE: los dirigidos a su email;
     * ADMIN: los de su negocio; OWNER: todos, pero solo como auditoría de volumen (docs/01 §2.1):
     * email del destinatario enmascarado y sin cuerpo ni acciones, porque el OWNER no tiene
     * relación con los clientes de cada negocio (Ley 25.326, principio de finalidad).
     *
     * @throws AccesoDenegadoException (403) EMPLEADO (no tiene bandeja)
     */
    @Transactional(readOnly = true)
    public PaginaResponse<NotificacionResponse> listar(Integer pagina, Integer tamanio) {
        UsuarioAutenticado usuario = authContext.usuarioActual();
        Pageable pageable = paginacion(pagina, tamanio);
        if (usuario.rol() == RolSistema.OWNER) {
            return PaginaResponse.de(notificacionRepository.findTodas(pageable),
                    NotificacionSimuladaService::aResponseAuditoria);
        }
        Page<NotificacionSimulada> page = switch (usuario.rol()) {
            case OWNER -> throw new IllegalStateException("El OWNER se resuelve con la vista de auditoría");
            case ADMIN -> notificacionRepository.findByNegocioId(authContext.negocioIdActual(), pageable);
            case CLIENTE -> notificacionRepository.findDeDestinatario(EmailNormalizer.normalizar(usuario.email()),
                    pageable);
            case EMPLEADO -> throw new AccesoDenegadoException("La bandeja de emails no está disponible para empleados.");
        };
        return PaginaResponse.de(page, NotificacionSimuladaService::aResponse);
    }

    static Pageable paginacion(Integer pagina, Integer tamanio) {
        int p = pagina == null || pagina < 0 ? 0 : pagina;
        int t = tamanio == null || tamanio <= 0 ? TAMANIO_PAGINA_DEFECTO : Math.min(tamanio, TAMANIO_PAGINA_MAXIMO);
        return PageRequest.of(p, t, Sort.by(Sort.Order.desc("enviadoAt"), Sort.Order.desc("id")));
    }

    static NotificacionResponse aResponse(NotificacionSimulada n) {
        Turno turno = n.getTurno();
        return new NotificacionResponse(n.getId(), n.getNegocio().getId(), n.getNegocio().getNombre(),
                turno != null ? turno.getId() : null, turno != null ? turno.getCodigoReserva() : null,
                n.getDestinatarioEmail(), n.getTipoEvento(), n.getAsunto(), n.getCuerpoHtml(),
                BandejaSimuladaNotificacionProvider.deserializar(n.getAccionesJson()), n.getEnviadoAt());
    }

    /** Vista del OWNER: metadatos sin datos personales del cliente ni contenido del email. */
    static NotificacionResponse aResponseAuditoria(NotificacionSimulada n) {
        Turno turno = n.getTurno();
        return new NotificacionResponse(n.getId(), n.getNegocio().getId(), n.getNegocio().getNombre(),
                turno != null ? turno.getId() : null, turno != null ? turno.getCodigoReserva() : null,
                enmascararEmail(n.getDestinatarioEmail()), n.getTipoEvento(), n.getAsunto(), null, List.of(),
                n.getEnviadoAt());
    }

    /** {@code juan.perez@mail.com} → {@code j***@mail.com}. */
    static String enmascararEmail(String email) {
        if (email == null) {
            return null;
        }
        int arroba = email.indexOf('@');
        if (arroba <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(arroba);
    }

    // ------------------------------------------------------------------
    // Helpers de plantilla
    // ------------------------------------------------------------------

    private void enviar(Turno turno, TipoNotificacion tipo, String asunto, String cuerpo,
            List<AccionNotificacion> acciones) {
        notificacionProvider.enviar(new MensajeNotificacion(turno.getNegocio(), turno,
                turno.getCliente().getEmail(), tipo, asunto, cuerpo, acciones));
    }

    /** Cláusula resumida de la política de 48 hs / no reembolso (docs/03 §2). */
    String clausulaPolitica() {
        int horas = reservaProperties.politicaReprogramacionHoras();
        return "Podés reprogramar sin costo hasta " + horas + " horas antes del turno. Si cancelás sin reprogramar "
                + "o con menos de " + horas + " horas de anticipación, no se devuelve el dinero abonado. "
                + "Si el negocio cancela por un imprevisto, podés reprogramar sin cargo o recibir el reembolso del 100%.";
    }

    private static String encabezado(String tituloHtml) {
        return "<div style=\"font-family:Arial,Helvetica,sans-serif;color:#1E293B;background:#F8FAFC;padding:24px\">"
                + "<h2 style=\"color:#1E293B\">" + tituloHtml + "</h2>";
    }

    private static String parrafo(String contenidoHtml) {
        return "<p>" + contenidoHtml + "</p>";
    }

    private static String fila(String etiqueta, String valor) {
        return "<tr><td style=\"padding:4px 12px 4px 0;color:#64748B\">" + FormatoTexto.html(etiqueta)
                + "</td><td style=\"padding:4px 0\"><strong>" + FormatoTexto.html(valor) + "</strong></td></tr>";
    }

    private static String tabla(String... filas) {
        return "<table style=\"border-collapse:collapse\">" + String.join("", filas) + "</table>";
    }

    private static String pie() {
        return "<p style=\"color:#64748B;font-size:12px\">Email simulado enviado por Milo. "
                + "Atención exclusivamente presencial en la dirección del local.</p></div>";
    }
}
