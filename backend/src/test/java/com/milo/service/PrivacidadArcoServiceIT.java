package com.milo.service;

import static com.milo.support.SeedIds.*;
import static com.milo.support.TurnoSql.turno;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.milo.config.ClockConfig;
import com.milo.dto.auth.LoginRequest;
import com.milo.dto.privacidad.ExportacionDatosResponse;
import com.milo.dto.privacidad.SupresionDatosRequest;
import com.milo.dto.privacidad.SupresionDatosResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.CredencialesInvalidasException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.repository.TurnoRepository;
import com.milo.support.IntegracionTestBase;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supresión ARCO (Ley 25.326 art. 16, docs/04 §1.5) ejecutada DE VERDAD sobre el seed: las
 * actualizaciones masivas JPQL corren contra PostgreSQL y se verifica con SQL plano que no quede
 * ningún dato personal del titular en clientes, notificaciones_simuladas,
 * cliente_negocio.notas_internas ni turnos.comprobante_url, y que los turnos contables se
 * conserven.
 */
@Transactional
@DisplayName("PrivacidadArcoService: supresión real sobre PostgreSQL")
class PrivacidadArcoServiceIT extends IntegracionTestBase {

    /** Datos personales de Tomás Gutiérrez (seed) que no pueden sobrevivir a la supresión. */
    static final List<String> DATOS_PERSONALES_TOMAS = List.of(
            "Tomás Gutiérrez", "Gutiérrez", "tomas.g@yahoo.com.ar", "tomas.g", "35444555", "6000-0003");

    @Autowired
    PrivacidadArcoService privacidadArcoService;

    @Autowired
    NotificacionSimuladaService notificacionService;

    @Autowired
    TurnoRepository turnoRepository;

    @Autowired
    AuthService authService;

    @Autowired
    PasswordEncoder passwordEncoder;

    @PersistenceContext
    EntityManager entityManager;

    UUID turnoConComprobante;
    UUID checkoutPendiente;
    String hashOriginal;

    @BeforeEach
    void prepararDatosPersonalesDeTomas() {
        // 1. Email 1 real (cuerpo con nombre, código y datos del turno) generado por el servicio.
        notificacionService.enviarConfirmacion(turnoRepository.findConDetalleById(TRN_103).orElseThrow());
        // 2. Email dirigido a su dirección sin turno asociado (también debe disociarse).
        jdbc.update("""
                insert into notificaciones_simuladas (negocio_id, turno_id, destinatario_email, tipo_evento, asunto,
                                                      cuerpo_html)
                values (?, null, 'Tomas.G@yahoo.com.ar', 'CONFIRMACION_TURNO', 'Novedades del local',
                        '<p>Hola Tomás Gutiérrez (DNI 35444555), tel +54 9 11 6000-0003</p>')
                """, NEGOCIO_BARBERIA);
        // 3. Notas internas de ambos negocios sobre el cliente.
        jdbc.update("update cliente_negocio set notas_internas = 'Tomás Gutiérrez prefiere turnos tarde, "
                + "tel 6000-0003' where cliente_id = ?", TOMAS_CLIENTE);
        // 4. Turno pagado por transferencia con un comprobante cuyo nombre eligió el cliente.
        turnoConComprobante = turno(jdbc).cliente(TOMAS_CLIENTE).fecha(hoy().minusDays(12))
                .empleado(CAMILA_EMPLEADO).servicio(SRV_MANICURIA).horario(LocalTime.of(12, 0), LocalTime.of(12, 45))
                .estado("FINALIZADO").metodoPago("TRANSFERENCIA").monto("18000")
                .comprobante("simulado://comprobantes/tomas-gutierrez-dni-35444555.pdf").insertar();
        // 5. Checkout PENDIENTE_PAGO con bloqueo vigente (sin dinero: se cancela con la supresión).
        checkoutPendiente = turno(jdbc).cliente(TOMAS_CLIENTE).negocio(NEGOCIO_BARBERIA).empleado(LUCAS_EMPLEADO)
                .servicio(SRV_CORTE_CLASICO).fecha(hoy().plusDays(10)).horario(LocalTime.of(10, 0), LocalTime.of(10, 50))
                .estado("PENDIENTE_PAGO").metodoPago(null).monto("16500")
                .bloqueo(OffsetDateTime.now(ClockConfig.ZONA_ARGENTINA).plusMinutes(14)).insertar();

        hashOriginal = jdbc.queryForObject("select password_hash from clientes where id = ?", String.class,
                TOMAS_CLIENTE);
        // Precondición: los datos personales existen antes de suprimir.
        assertThat(apariciones("Gutiérrez")).isPositive();
        assertThat(apariciones("tomas.g@yahoo.com.ar")).isPositive();

        autenticarComo(cliente(TOMAS_CLIENTE, EMAIL_TOMAS));
    }

    @Test
    void anonimizaAlTitularConLosValoresExactosDelDoc04() {
        privacidadArcoService.suprimir(new SupresionDatosRequest(true, PASSWORD_CLIENTE));

        Map<String, Object> fila = jdbc.queryForMap("select * from clientes where id = ?", TOMAS_CLIENTE);
        assertThat(fila.get("nombre_completo")).isEqualTo("Usuario Anonimizado");
        assertThat((String) fila.get("email")).matches("anon_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}@milo\\.local");
        assertThat(fila.get("telefono")).isEqualTo("0000000000");
        assertThat(fila.get("dni")).isNull();
        assertThat(fila.get("anonimizado")).isEqualTo(true);
        // Contraseña inutilizable: hash nuevo que no corresponde a la contraseña anterior.
        assertThat(fila.get("password_hash")).isNotEqualTo(hashOriginal);
        assertThat(passwordEncoder.matches(PASSWORD_CLIENTE, (String) fila.get("password_hash"))).isFalse();
        // El consentimiento histórico se conserva (prueba del consentimiento otorgado).
        assertThat(fila.get("acepto_ley_25326")).isEqualTo(true);
        assertThat(fila.get("fecha_consentimiento")).isNotNull();
    }

    @Test
    void noQuedaNingunDatoPersonalEnNingunaTablaDerivada() {
        privacidadArcoService.suprimir(new SupresionDatosRequest(true, PASSWORD_CLIENTE));

        for (String dato : DATOS_PERSONALES_TOMAS) {
            assertThat(apariciones(dato)).as("apariciones de '%s' tras la supresión", dato).isZero();
        }
        // Notificaciones: disociadas (no borradas) hacia el email anónimo y con cuerpo neutro.
        String emailAnonimo = jdbc.queryForObject("select email from clientes where id = ?", String.class,
                TOMAS_CLIENTE);
        List<Map<String, Object>> notificaciones = jdbc.queryForList(
                "select destinatario_email, cuerpo_html, tipo_evento, turno_id from notificaciones_simuladas");
        assertThat(notificaciones).hasSize(2).allSatisfy(n -> {
            assertThat(n.get("destinatario_email")).isEqualTo(emailAnonimo);
            assertThat(n.get("cuerpo_html")).isEqualTo(PrivacidadArcoService.CUERPO_NOTIFICACION_SUPRIMIDA);
        });
        // Cartera: vínculos conservados, notas borradas.
        assertThat(jdbc.queryForList("select notas_internas from cliente_negocio where cliente_id = ?", String.class,
                TOMAS_CLIENTE)).hasSize(2).containsOnlyNulls();
        // Comprobante: se conserva que existió, con un nombre neutro.
        assertThat(jdbc.queryForObject("select comprobante_url from turnos where id = ?", String.class,
                turnoConComprobante)).isEqualTo(PagoSimuladoService.PREFIJO_COMPROBANTE + jdbc.queryForObject(
                "select codigo_reserva from turnos where id = ?", String.class, turnoConComprobante)
                + "/comprobante-suprimido");
    }

    @Test
    void conservaLosTurnosContablesYCancelaElCheckoutPendiente() {
        SupresionDatosResponse respuesta = privacidadArcoService.suprimir(new SupresionDatosRequest(true, PASSWORD_CLIENTE));

        assertThat(respuesta.turnosConservados()).isEqualTo(4);
        assertThat(respuesta.checkoutsCancelados()).isEqualTo(1);
        assertThat(respuesta.notificacionesDisociadas()).isEqualTo(2);
        assertThat(respuesta.vinculosConservados()).isEqualTo(2);

        Map<String, Map<String, Object>> turnos = new java.util.HashMap<>();
        jdbc.queryForList("select * from turnos where cliente_id = ?", TOMAS_CLIENTE)
                .forEach(t -> turnos.put(String.valueOf(t.get("id")), t));
        assertThat(turnos).hasSize(4);
        // TRN-103 FINALIZADO y TRN-105 CANCELADO intactos (monto, medio de pago, estado).
        assertThat(turnos.get(TRN_103.toString())).containsEntry("estado", "FINALIZADO")
                .containsEntry("metodo_pago", "MERCADO_PAGO");
        assertThat(turnos.get(TRN_105.toString())).containsEntry("estado", "CANCELADO")
                .containsEntry("cancelado_por", "CLIENTE").containsEntry("reembolsado", false);
        assertThat(jdbc.queryForObject("select sum(monto_ars) from turnos where cliente_id = ? and estado <> "
                + "'CANCELADO' or id = ?", java.math.BigDecimal.class, TOMAS_CLIENTE, TRN_105))
                .isEqualByComparingTo("52000");
        // Checkout con bloqueo vigente: cancelado por el CLIENTE, sin reembolso.
        assertThat(turnos.get(checkoutPendiente.toString())).containsEntry("estado", "CANCELADO")
                .containsEntry("cancelado_por", "CLIENTE").containsEntry("reembolsado", false);
    }

    @Test
    void laSupresionEsIrreversibleElTitularYaNoPuedeIngresarNiRepetirla() {
        privacidadArcoService.suprimir(new SupresionDatosRequest(true, PASSWORD_CLIENTE));

        assertThatThrownBy(() -> authService.login(new LoginRequest(EMAIL_TOMAS, PASSWORD_CLIENTE)))
                .isInstanceOf(CredencialesInvalidasException.class);
        assertThatThrownBy(() -> privacidadArcoService.suprimir(new SupresionDatosRequest(true, PASSWORD_CLIENTE)))
                .isInstanceOf(RecursoNoEncontradoException.class);
        // El email liberado puede reutilizarse en una cuenta nueva (el anónimo ocupa otro valor).
        assertThat(authService.emailRegistrado(EMAIL_TOMAS)).isFalse();
    }

    @Test
    void conTurnosConfirmadosFuturosLaSupresionSeBloqueaSinModificarNada() {
        autenticarComo(cliente(JUAN_CLIENTE, EMAIL_JUAN));
        Map<String, Object> antes = jdbc.queryForMap("select * from clientes where id = ?", JUAN_CLIENTE);

        assertThatThrownBy(() -> privacidadArcoService.suprimir(new SupresionDatosRequest(true, PASSWORD_CLIENTE)))
                .isInstanceOf(ConflictoException.class)
                .hasMessageContaining("TRN-101").hasMessageContaining("TRN-104");

        assertThat(jdbc.queryForMap("select * from clientes where id = ?", JUAN_CLIENTE)).isEqualTo(antes);
    }

    /**
     * Acceso (art. 14): la exportación incluye las notas internas que cada negocio registró sobre
     * el titular, asociadas a su negocio, y nunca las notas de otro cliente.
     */
    @Test
    void laExportacionIncluyeLasNotasDeCadaNegocioSinMezclarlasConLasDeOtrosClientes() {
        jdbc.update("update cliente_negocio set notas_internas = ? where cliente_id = ? and negocio_id = ?",
                "Belgrano: prefiere turnos tarde", TOMAS_CLIENTE, NEGOCIO_BELGRANO);
        jdbc.update("update cliente_negocio set notas_internas = ? where cliente_id = ? and negocio_id = ?",
                "Barbería: corte con tijera", TOMAS_CLIENTE, NEGOCIO_BARBERIA);
        jdbc.update("update cliente_negocio set notas_internas = ? where cliente_id = ?",
                "Nota sobre Juan que Tomás no debe ver", JUAN_CLIENTE);
        jdbc.update("update cliente_negocio set notas_internas = ? where cliente_id = ?",
                "Nota sobre Flor que Tomás no debe ver", FLOR_CLIENTE);

        ExportacionDatosResponse exportacion = privacidadArcoService.exportar();

        Map<UUID, String> notasPorNegocio = new java.util.HashMap<>();
        exportacion.negociosVinculados().forEach(v -> notasPorNegocio.put(v.negocioId(), v.notasInternas()));
        assertThat(notasPorNegocio).containsOnly(
                Map.entry(NEGOCIO_BELGRANO, "Belgrano: prefiere turnos tarde"),
                Map.entry(NEGOCIO_BARBERIA, "Barbería: corte con tijera"));

        // Del otro lado: Juan ve solo las suyas y una nota nula se exporta como null.
        jdbc.update("update cliente_negocio set notas_internas = null where cliente_id = ? and negocio_id = ?",
                JUAN_CLIENTE, NEGOCIO_BARBERIA);
        autenticarComo(cliente(JUAN_CLIENTE, EMAIL_JUAN));
        ExportacionDatosResponse deJuan = privacidadArcoService.exportar();
        assertThat(deJuan.negociosVinculados())
                .extracting(ExportacionDatosResponse.VinculoNegocio::negocioId,
                        ExportacionDatosResponse.VinculoNegocio::notasInternas)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(NEGOCIO_BELGRANO, "Nota sobre Juan que Tomás no debe ver"),
                        org.assertj.core.groups.Tuple.tuple(NEGOCIO_BARBERIA, null));
    }

    @Test
    void laSupresionBorraLasNotasDelTitularEnTodosSusVinculosSinTocarLasDeOtrosClientes() {
        jdbc.update("update cliente_negocio set notas_internas = 'Nota sobre Juan' where cliente_id = ?", JUAN_CLIENTE);

        privacidadArcoService.suprimir(new SupresionDatosRequest(true, PASSWORD_CLIENTE));

        assertThat(jdbc.queryForList("select notas_internas from cliente_negocio where cliente_id = ?", String.class,
                TOMAS_CLIENTE)).hasSize(2).containsOnlyNulls();
        assertThat(jdbc.queryForList("select notas_internas from cliente_negocio where cliente_id = ?", String.class,
                JUAN_CLIENTE)).hasSize(2).containsOnly("Nota sobre Juan");
    }

    /**
     * Motivo de cancelación (texto libre): el escrito por el cliente se reemplaza completo, el del
     * negocio pierde solo los identificadores del titular y los textos fijos del sistema se
     * conservan. Incluye un turno CONFIRMADO ya pasado en espera de decisión (lo toma también el
     * {@code FOR UPDATE} de no terminales) con comprobante, para verificar que depurar su motivo
     * en memoria no pisa el comprobante disociado por el bulk update al hacer flush.
     */
    @Test
    void disociaLosMotivosDeCancelacionSegunQuienLosEscribio() {
        UUID motivoDelCliente = turno(jdbc).cliente(TOMAS_CLIENTE).negocio(NEGOCIO_BARBERIA).empleado(LUCAS_EMPLEADO)
                .servicio(SRV_CORTE_CLASICO).fecha(hoy().minusDays(20)).horario(LocalTime.of(10, 0), LocalTime.of(10, 50))
                .estado("CANCELADO").cancelado("CLIENTE", "No llego, soy Tomás Gutiérrez: llamame al +54 9 11 6000-0003")
                .insertar();
        UUID motivoDelEmpleado = turno(jdbc).cliente(TOMAS_CLIENTE).negocio(NEGOCIO_BARBERIA).empleado(LUCAS_EMPLEADO)
                .servicio(SRV_CORTE_CLASICO).fecha(hoy().minusDays(21)).horario(LocalTime.of(10, 0), LocalTime.of(10, 50))
                .estado("CANCELADO").reembolsado(true)
                .cancelado("EMPLEADO", "Avisamos a Tomás Gutiérrez (tomas.g@yahoo.com.ar, DNI 35444555): corte de luz.")
                .insertar();
        UUID esperandoDecision = turno(jdbc).cliente(TOMAS_CLIENTE).negocio(NEGOCIO_BARBERIA).empleado(LUCAS_EMPLEADO)
                .servicio(SRV_CORTE_CLASICO).fecha(hoy().minusDays(22)).horario(LocalTime.of(10, 0), LocalTime.of(10, 50))
                .estado("CONFIRMADO").metodoPago("TRANSFERENCIA").comprobante("simulado://comprobantes/gutierrez.pdf")
                .cancelado("ADMIN", "El local cierra. Le avisamos a GUTIÉRREZ por teléfono.").insertar();

        privacidadArcoService.suprimir(new SupresionDatosRequest(true, PASSWORD_CLIENTE));
        entityManager.flush(); // lo que haría el commit: ninguna entidad sucia debe pisar los bulk updates

        assertThat(motivo(motivoDelCliente)).isEqualTo(PrivacidadArcoService.MOTIVO_SUPRIMIDO);
        assertThat(motivo(motivoDelEmpleado))
                .isEqualTo("Avisamos a [dato suprimido] ([dato suprimido], DNI [dato suprimido]): corte de luz.");
        assertThat(motivo(esperandoDecision)).isEqualTo("El local cierra. Le avisamos a [dato suprimido] por teléfono.");
        assertThat(jdbc.queryForObject("select comprobante_url from turnos where id = ?", String.class,
                esperandoDecision)).endsWith("/comprobante-suprimido");
        // Textos fijos del sistema (sin datos personales): se conservan.
        assertThat(motivo(TRN_105)).isEqualTo(CancelacionService.MOTIVO_CLIENTE_CON_PAGO);
        assertThat(motivo(checkoutPendiente)).isEqualTo(CancelacionService.MOTIVO_CLIENTE_SIN_PAGO);
        // Quién canceló y el reembolso (registro contable) no cambian.
        assertThat(jdbc.queryForMap("select cancelado_por, reembolsado from turnos where id = ?", motivoDelEmpleado))
                .containsEntry("cancelado_por", "EMPLEADO").containsEntry("reembolsado", true);
        for (String dato : DATOS_PERSONALES_TOMAS) {
            assertThat(apariciones(dato)).as("apariciones de '%s' tras la supresión", dato).isZero();
        }
    }

    private String motivo(UUID turnoId) {
        return jdbc.queryForObject("select motivo_cancelacion from turnos where id = ?", String.class, turnoId);
    }

    /** Cantidad de celdas con el dato en todas las columnas que pueden contener datos personales. */
    private long apariciones(String dato) {
        String patron = "%" + dato.toLowerCase() + "%";
        return jdbc.queryForObject("""
                select
                  (select count(*) from clientes
                     where lower(nombre_completo) like ? or lower(email) like ? or lower(telefono) like ?
                        or lower(coalesce(dni, '')) like ?)
                + (select count(*) from notificaciones_simuladas
                     where lower(destinatario_email) like ? or lower(cuerpo_html) like ? or lower(asunto) like ?
                        or lower(coalesce(acciones_json::text, '')) like ?)
                + (select count(*) from cliente_negocio where lower(coalesce(notas_internas, '')) like ?)
                + (select count(*) from turnos
                     where lower(coalesce(comprobante_url, '')) like ? or lower(coalesce(motivo_cancelacion, '')) like ?)
                """, Long.class, patron, patron, patron, patron, patron, patron, patron, patron, patron, patron, patron);
    }
}
