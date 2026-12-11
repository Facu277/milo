package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.milo.config.ReservaProperties;
import com.milo.config.security.AuthContext;
import com.milo.config.security.JwtService;
import com.milo.config.security.LimitesDeIntentos;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.ClienteNegocio;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.NotificacionSimulada;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import com.milo.domain.enums.RolSistema;
import com.milo.domain.enums.TipoNotificacion;
import com.milo.dto.auth.AuthResponse;
import com.milo.dto.auth.RegistroClienteRequest;
import com.milo.dto.privacidad.DatosPersonalesResponse;
import com.milo.dto.privacidad.ExportacionDatosResponse;
import com.milo.dto.privacidad.RectificacionDatosRequest;
import com.milo.dto.privacidad.RectificacionDatosResponse;
import com.milo.dto.privacidad.SupresionDatosRequest;
import com.milo.dto.privacidad.SupresionDatosResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.ConsentimientoRequeridoException;
import com.milo.exception.EmailYaRegistradoException;
import com.milo.exception.MiloException;
import com.milo.exception.PasswordActualIncorrectaException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.ClienteRepository;
import com.milo.repository.NotificacionSimuladaRepository;
import com.milo.repository.OwnerRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Derechos ARCO del cliente (Ley 25.326 arts. 14 y 16, docs/04 §1.5) y escenarios obligatorios
 * de docs/06 Paso 3: rechazo de registro sin consentimiento y anonimización irreversible.
 */
@ExtendWith(MockitoExtension.class)
class PrivacidadArcoServiceTest {

    /** Jueves 10/12/2026 10:00 (Argentina). */
    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);
    private static final Clock CLOCK = Fixtures.clockEn(HOY, LocalTime.of(10, 0));
    private static final OffsetDateTime AHORA = OffsetDateTime.now(CLOCK);

    private static final String EMAIL = "juan.perez@cliente.test";
    private static final String TELEFONO = "1155550000";
    private static final String DNI = "30123456";
    /** Contraseña actual del titular (reautenticación de cambio de email y supresión). */
    private static final String PASSWORD_ACTUAL = "Milo2026!";
    private static final String HASH_ORIGINAL = "$2a$10$hashOriginalDelClienteQueNoDebeSobrevivir0000000000";
    private static final String NOTAS = "Prefiere turnos a la mañana. Alergia a la lavanda.";
    private static final String REGEX_EMAIL_ANONIMO =
            "^anon_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}@milo\\.local$";

    @Mock private ClienteRepository clienteRepository;
    @Mock private ClienteNegocioRepository clienteNegocioRepository;
    @Mock private TurnoRepository turnoRepository;
    @Mock private NotificacionSimuladaRepository notificacionRepository;
    @Mock private AuthService authService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthContext authContext;

    private final ReservaProperties props = new ReservaProperties(15, 48, 3);
    private PrivacidadArcoService service;

    private Negocio negocio;
    private Negocio otroNegocio;
    private Servicio servicio;
    private UsuarioNegocio sofia;
    private Cliente cliente;

    @BeforeEach
    void setUp() {
        service = nuevoService(passwordEncoder);
        negocio = Fixtures.negocio(true);
        otroNegocio = Fixtures.negocio(false);
        otroNegocio.setNombre("Barbería Palermo");
        servicio = Fixtures.servicio(negocio, "Limpieza Facial Profunda", 60);
        servicio.setMontoArs(new BigDecimal("28500.00"));
        sofia = Fixtures.usuario(negocio, "Sofia Mendez", RolSistema.EMPLEADO);
        cliente = Fixtures.cliente("Juan Perez", false);
        cliente.setDni(DNI);
        cliente.setPasswordHash(HASH_ORIGINAL);
        cliente.setCreatedAt(OffsetDateTime.parse("2026-02-01T10:00:00-03:00"));
        lenient().when(authContext.usuarioActual())
                .thenReturn(new UsuarioAutenticado(cliente.getId(), cliente.getEmail(), RolSistema.CLIENTE, null));
        lenient().when(clienteRepository.saveAndFlush(any(Cliente.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(passwordEncoder.encode(anyString())).thenAnswer(inv -> "$2a$10$nuevo:" + inv.getArgument(0));
        lenient().when(passwordEncoder.matches(PASSWORD_ACTUAL, HASH_ORIGINAL)).thenReturn(true);
    }

    private PrivacidadArcoService nuevoService(PasswordEncoder encoder) {
        return new PrivacidadArcoService(clienteRepository, clienteNegocioRepository, turnoRepository,
                notificacionRepository, authService, encoder, props, authContext, CLOCK);
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private Turno turno(Negocio n, LocalDate fecha, String inicio, String fin, EstadoTurno estado) {
        Servicio s = n == negocio ? servicio : Fixtures.servicio(n, "Corte Clásico", 30);
        UsuarioNegocio e = n == negocio ? sofia : Fixtures.usuario(n, "Lucas Sosa", RolSistema.EMPLEADO);
        Turno t = Fixtures.turno(n, e, s, fecha, inicio, fin, estado);
        t.setCliente(cliente);
        return t;
    }

    private Turno turno(LocalDate fecha, String inicio, String fin, EstadoTurno estado) {
        return turno(negocio, fecha, inicio, fin, estado);
    }

    private void clienteBloqueable() {
        when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.of(cliente));
    }

    private void noTerminales(Turno... turnos) {
        when(turnoRepository.bloquearNoTerminalesDeCliente(cliente.getId())).thenReturn(List.of(turnos));
    }

    private static SupresionDatosRequest confirmado() {
        return new SupresionDatosRequest(true, PASSWORD_ACTUAL);
    }

    private void verificarClienteIntacto() {
        assertThat(cliente.getNombreCompleto()).isEqualTo("Juan Perez");
        assertThat(cliente.getEmail()).isEqualTo(EMAIL);
        assertThat(cliente.getTelefono()).isEqualTo(TELEFONO);
        assertThat(cliente.getDni()).isEqualTo(DNI);
        assertThat(cliente.getPasswordHash()).isEqualTo(HASH_ORIGINAL);
        assertThat(cliente.isAnonimizado()).isFalse();
    }

    private void verificarSinEscriturasDeSupresion() {
        verify(clienteRepository, never()).saveAndFlush(any());
        verify(clienteRepository, never()).save(any());
        verify(turnoRepository, never()).saveAll(any());
        verify(turnoRepository, never()).save(any());
        verify(turnoRepository, never()).disociarComprobantesDeCliente(any(), any());
        verify(notificacionRepository, never()).disociarDeCliente(any(), any(), any(), any());
        verify(clienteNegocioRepository, never()).limpiarNotasDeCliente(any());
        verify(passwordEncoder, never()).encode(any());
    }

    private static List<String> nombresDeComponentes(Class<?> record) {
        return Arrays.stream(record.getRecordComponents()).map(RecordComponent::getName)
                .map(n -> n.toLowerCase(Locale.ROOT)).toList();
    }

    private NotificacionSimulada notificacion(Turno t, TipoNotificacion tipo) {
        NotificacionSimulada n = new NotificacionSimulada();
        n.setId(UUID.randomUUID());
        n.setNegocio(t.getNegocio());
        n.setTurno(t);
        n.setDestinatarioEmail(EMAIL);
        n.setTipoEvento(tipo);
        n.setAsunto("Turno confirmado en " + t.getNegocio().getNombre());
        n.setCuerpoHtml("<p>Hola Juan Perez</p>");
        n.setEnviadoAt(AHORA.minusDays(3));
        return n;
    }

    // ==================================================================
    // Acceso (art. 14)
    // ==================================================================

    @Nested
    @DisplayName("exportar (derecho de acceso)")
    class Exportar {

        @Test
        void debeExportarDatosPersonalesConFechaDeConsentimientoSinPasswordHash() {
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.of(cliente));

            ExportacionDatosResponse r = service.exportar();

            DatosPersonalesResponse titular = r.titular();
            assertThat(titular.id()).isEqualTo(cliente.getId());
            assertThat(titular.nombreCompleto()).isEqualTo("Juan Perez");
            assertThat(titular.email()).isEqualTo(EMAIL);
            assertThat(titular.telefono()).isEqualTo(TELEFONO);
            assertThat(titular.dni()).isEqualTo(DNI);
            assertThat(titular.aceptoLey25326()).isTrue();
            assertThat(titular.fechaConsentimiento()).isEqualTo(OffsetDateTime.parse("2026-02-01T10:00:00-03:00"));
            assertThat(titular.fechaAlta()).isEqualTo(cliente.getCreatedAt());
            assertThat(nombresDeComponentes(DatosPersonalesResponse.class)).noneMatch(n -> n.contains("password"));
            assertThat(nombresDeComponentes(ExportacionDatosResponse.class)).noneMatch(n -> n.contains("password"));
            assertThat(r.generadoEn()).isEqualTo(AHORA);
            assertThat(r.marcoLegal()).contains("25.326").contains("art. 14");
        }

        @Test
        void debeExportarVinculosConNombreDelNegocioPrimerTurnoYNotasInternasDeCadaNegocio() {
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.of(cliente));
            ClienteNegocio v1 = Fixtures.vinculo(cliente, negocio, NOTAS);
            ClienteNegocio v2 = new ClienteNegocio(cliente, otroNegocio, OffsetDateTime.parse("2026-05-10T15:00:00-03:00"));
            v2.setNotasInternas("Cliente conflictivo");
            when(clienteNegocioRepository.findVinculosDeCliente(cliente.getId())).thenReturn(List.of(v1, v2));

            ExportacionDatosResponse r = service.exportar();

            assertThat(r.negociosVinculados()).extracting(ExportacionDatosResponse.VinculoNegocio::negocioId)
                    .containsExactly(negocio.getId(), otroNegocio.getId());
            assertThat(r.negociosVinculados()).extracting(ExportacionDatosResponse.VinculoNegocio::negocioNombre)
                    .containsExactly("Estética Belgrano", "Barbería Palermo");
            assertThat(r.negociosVinculados()).extracting(ExportacionDatosResponse.VinculoNegocio::primerTurnoAt)
                    .containsExactly(OffsetDateTime.parse("2026-03-01T10:00:00-03:00"),
                            OffsetDateTime.parse("2026-05-10T15:00:00-03:00"));
            // Cada nota queda asociada a SU negocio (no se mezclan entre vínculos).
            assertThat(r.negociosVinculados()).extracting(ExportacionDatosResponse.VinculoNegocio::notasInternas)
                    .containsExactly(NOTAS, "Cliente conflictivo");
            assertThat(r.aclaraciones()).anyMatch(a -> a.toLowerCase(Locale.ROOT).contains("notas internas")
                    && a.contains("responsable"));
            assertThat(r.aclaraciones()).noneMatch(a -> a.contains("no se incluyen"));
        }

        @Test
        void vinculoSinNotasSeExportaConNotasNulas() {
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.of(cliente));
            when(clienteNegocioRepository.findVinculosDeCliente(cliente.getId()))
                    .thenReturn(List.of(Fixtures.vinculo(cliente, negocio, null)));

            ExportacionDatosResponse r = service.exportar();

            assertThat(r.negociosVinculados()).singleElement().satisfies(v -> {
                assertThat(v.negocioId()).isEqualTo(negocio.getId());
                assertThat(v.notasInternas()).isNull();
            });
        }

        @Test
        void soloSeLeenLosVinculosDelTitularDelToken() {
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.of(cliente));

            service.exportar();

            verify(clienteNegocioRepository).findVinculosDeCliente(cliente.getId());
            verify(clienteNegocioRepository, never()).findCarteraDeNegocio(any());
            verify(clienteNegocioRepository, never()).findEnCartera(any(), any());
        }

        @Test
        void elToStringDeLaExportacionYDelVinculoNoExponenLasNotas() {
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.of(cliente));
            when(clienteNegocioRepository.findVinculosDeCliente(cliente.getId()))
                    .thenReturn(List.of(Fixtures.vinculo(cliente, negocio, NOTAS)));

            ExportacionDatosResponse r = service.exportar();

            assertThat(r.toString()).doesNotContain("lavanda");
            assertThat(r.negociosVinculados().getFirst().toString()).doesNotContain("lavanda")
                    .contains("notasInternas=***");
            assertThat(new ExportacionDatosResponse.VinculoNegocio(negocio.getId(), "X", null, null).toString())
                    .contains("notasInternas=null");
        }

        @Test
        void debeExportarTurnosDeTodosLosNegociosConMontoYMedioDePago() {
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.of(cliente));
            Turno t1 = turno(HOY.plusDays(5), "10:00", "11:00", EstadoTurno.CONFIRMADO);
            t1.setMetodoPago(MetodoPago.MERCADO_PAGO);
            Turno t2 = turno(otroNegocio, HOY.minusDays(20), "15:00", "15:30", EstadoTurno.FINALIZADO);
            t2.setMetodoPago(MetodoPago.TRANSFERENCIA);
            when(turnoRepository.findDeCliente(cliente.getId())).thenReturn(List.of(t1, t2));

            ExportacionDatosResponse r = service.exportar();

            assertThat(r.turnos()).hasSize(2);
            assertThat(r.turnos()).extracting(t -> t.negocioId()).containsExactly(negocio.getId(), otroNegocio.getId());
            assertThat(r.turnos()).extracting(t -> t.codigoReserva())
                    .containsExactly(t1.getCodigoReserva(), t2.getCodigoReserva());
            assertThat(r.turnos().get(0).montoArs()).isEqualByComparingTo("28500.00");
            assertThat(r.turnos().get(0).metodoPago()).isEqualTo(MetodoPago.MERCADO_PAGO);
            assertThat(r.turnos().get(0).reprogramable()).isTrue();
            assertThat(r.turnos().get(1).metodoPago()).isEqualTo(MetodoPago.TRANSFERENCIA);
        }

        @Test
        void debeExportarNotificacionesRecibidasBuscandoPorIdYEmailNormalizado() {
            cliente.setEmail("  Juan.Perez@Cliente.TEST ");
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.of(cliente));
            Turno t = turno(HOY.plusDays(5), "10:00", "11:00", EstadoTurno.CONFIRMADO);
            NotificacionSimulada n = notificacion(t, TipoNotificacion.CONFIRMACION_TURNO);
            when(notificacionRepository.findRecibidasPorCliente(cliente.getId(), EMAIL)).thenReturn(List.of(n));

            ExportacionDatosResponse r = service.exportar();

            assertThat(r.notificaciones()).singleElement().satisfies(x -> {
                assertThat(x.id()).isEqualTo(n.getId());
                assertThat(x.turnoId()).isEqualTo(t.getId());
                assertThat(x.tipoEvento()).isEqualTo(TipoNotificacion.CONFIRMACION_TURNO);
                assertThat(x.asunto()).isEqualTo(n.getAsunto());
            });
            verify(notificacionRepository).findRecibidasPorCliente(cliente.getId(), EMAIL);
        }

        @Test
        void elTitularSaleSiempreDelTokenNuncaDeUnParametro() {
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.of(cliente));

            service.exportar();

            verify(authContext).usuarioActual();
            verify(clienteNegocioRepository).findVinculosDeCliente(cliente.getId());
            verify(turnoRepository).findDeCliente(cliente.getId());
        }

        @Test
        void cuentaInexistenteOAnonimizadaResponde404SinConsultarNadaMas() {
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.exportar())
                    .isInstanceOf(RecursoNoEncontradoException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(RecursoNoEncontradoException.CODIGO);
            verifyNoInteractions(clienteNegocioRepository, turnoRepository, notificacionRepository);
        }

        @Test
        void exportarNoEscribeNada() {
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.of(cliente));

            service.exportar();

            verify(clienteRepository, never()).saveAndFlush(any());
            verify(clienteRepository, never()).save(any());
            verify(notificacionRepository, never()).reasignarDestinatario(any(), any(), any());
            verify(clienteNegocioRepository, never()).limpiarNotasDeCliente(any());
        }
    }

    // ==================================================================
    // Rectificación (art. 16)
    // ==================================================================

    @Nested
    @DisplayName("rectificar")
    class Rectificar {

        @Test
        void requestNuloResponde400SinTocarRepositorios() {
            assertThatThrownBy(() -> service.rectificar(null))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo("RECTIFICACION_VACIA");
            verifyNoInteractions(clienteRepository, notificacionRepository, authService);
        }

        @Test
        void requestSinNingunDatoResponde400SinTocarRepositorios() {
            assertThatThrownBy(() -> service.rectificar(new RectificacionDatosRequest(null, null, null, null, null)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo("RECTIFICACION_VACIA");
            verifyNoInteractions(clienteRepository, notificacionRepository, authService);
        }

        @Test
        void debeRectificarNombreYTelefonoSinEmitirTokenNiReasignarNotificaciones() {
            clienteBloqueable();

            RectificacionDatosResponse r = service.rectificar(
                    new RectificacionDatosRequest("  Juan Ignacio Perez ", " 11 4444-3333 ", null, null, null));

            ArgumentCaptor<Cliente> captor = ArgumentCaptor.forClass(Cliente.class);
            verify(clienteRepository).saveAndFlush(captor.capture());
            assertThat(captor.getValue().getNombreCompleto()).isEqualTo("Juan Ignacio Perez");
            assertThat(captor.getValue().getTelefono()).isEqualTo("11 4444-3333");
            assertThat(captor.getValue().getEmail()).isEqualTo(EMAIL);
            assertThat(r.camposModificados()).containsExactly("nombreCompleto", "telefono");
            assertThat(r.emailModificado()).isFalse();
            assertThat(r.nuevaSesion()).isNull();
            assertThat(r.datos().nombreCompleto()).isEqualTo("Juan Ignacio Perez");
            verify(authService, never()).emailRegistrado(any());
            verify(authService, never()).emitirTokenCliente(any());
            verifyNoInteractions(notificacionRepository);
        }

        @Test
        void debeRectificarEmailNormalizadoReasignarNotificacionesYEmitirTokenNuevo() {
            clienteBloqueable();
            when(authService.emailRegistrado("juan.nuevo@mail.com")).thenReturn(false);
            AuthResponse sesion = mock(AuthResponse.class);
            when(authService.emitirTokenCliente(any(Cliente.class))).thenReturn(sesion);
            when(notificacionRepository.reasignarDestinatario(cliente.getId(), EMAIL, "juan.nuevo@mail.com"))
                    .thenReturn(3);

            RectificacionDatosResponse r = service.rectificar(
                    new RectificacionDatosRequest(null, null, "  Juan.Nuevo@MAIL.com ", null, PASSWORD_ACTUAL));

            assertThat(cliente.getEmail()).isEqualTo("juan.nuevo@mail.com");
            assertThat(r.camposModificados()).containsExactly("email");
            assertThat(r.emailModificado()).isTrue();
            assertThat(r.nuevaSesion()).isSameAs(sesion);
            assertThat(r.datos().email()).isEqualTo("juan.nuevo@mail.com");
            ArgumentCaptor<Cliente> tokenPara = ArgumentCaptor.forClass(Cliente.class);
            InOrder orden = inOrder(authService, clienteRepository, notificacionRepository);
            orden.verify(authService).emailRegistrado("juan.nuevo@mail.com");
            orden.verify(clienteRepository).saveAndFlush(cliente);
            orden.verify(notificacionRepository).reasignarDestinatario(cliente.getId(), EMAIL, "juan.nuevo@mail.com");
            orden.verify(authService).emitirTokenCliente(tokenPara.capture());
            assertThat(tokenPara.getValue().getEmail()).isEqualTo("juan.nuevo@mail.com");
        }

        @Test
        void elEmailAnteriorSeNormalizaAntesDeReasignarNotificaciones() {
            cliente.setEmail("Juan.Perez@Cliente.test");
            clienteBloqueable();
            when(authService.emailRegistrado("otro@mail.com")).thenReturn(false);

            service.rectificar(new RectificacionDatosRequest(null, null, "otro@mail.com", null, PASSWORD_ACTUAL));

            verify(notificacionRepository).reasignarDestinatario(cliente.getId(), EMAIL, "otro@mail.com");
        }

        @Test
        void mismoEmailConOtrasMayusculasNoCuentaComoCambio() {
            clienteBloqueable();

            RectificacionDatosResponse r = service.rectificar(
                    new RectificacionDatosRequest(null, null, "JUAN.PEREZ@cliente.test", null, PASSWORD_ACTUAL));

            assertThat(r.emailModificado()).isFalse();
            assertThat(r.camposModificados()).isEmpty();
            verify(authService, never()).emailRegistrado(any());
            verify(authService, never()).emitirTokenCliente(any());
            verifyNoInteractions(notificacionRepository);
        }

        /**
         * Valores idénticos a los actuales: el servicio responde 200 con {@code camposModificados}
         * vacío (no 400). Se fija ese comportamiento; ver nota del reporte de QA.
         */
        @Test
        void valoresIdenticosALosActualesNoGuardanNiEmitenToken() {
            clienteBloqueable();

            RectificacionDatosResponse r = service.rectificar(
                    new RectificacionDatosRequest("Juan Perez", TELEFONO, EMAIL, null, PASSWORD_ACTUAL));

            assertThat(r.camposModificados()).isEmpty();
            assertThat(r.nuevaSesion()).isNull();
            verify(clienteRepository, never()).saveAndFlush(any());
            verifyNoInteractions(notificacionRepository);
        }

        @Test
        void emailDeOtraCuentaResponde409SinGuardarNiReasignarNiEmitirToken() {
            clienteBloqueable();
            when(authService.emailRegistrado("lucia.fernandez@milo.test")).thenReturn(true);

            assertThatThrownBy(() -> service.rectificar(
                    new RectificacionDatosRequest("Juan Ignacio", null, "Lucia.Fernandez@milo.test", null, PASSWORD_ACTUAL)))
                    .isInstanceOf(EmailYaRegistradoException.class)
                    .satisfies(e -> {
                        assertThat(((MiloException) e).getCodigo()).isEqualTo(EmailYaRegistradoException.CODIGO);
                        assertThat(((MiloException) e).getStatus().value()).isEqualTo(409);
                    });
            assertThat(cliente.getEmail()).isEqualTo(EMAIL);
            verify(clienteRepository, never()).saveAndFlush(any());
            verify(authService, never()).emitirTokenCliente(any());
            verifyNoInteractions(notificacionRepository);
        }

        @Test
        void carreraDetectadaPorLaBdSeTraduceA409SinReasignarNiEmitirToken() {
            clienteBloqueable();
            when(authService.emailRegistrado("nuevo@mail.com")).thenReturn(false);
            when(clienteRepository.saveAndFlush(any(Cliente.class)))
                    .thenThrow(new DataIntegrityViolationException("uk_clientes_email_lower"));

            assertThatThrownBy(() -> service.rectificar(new RectificacionDatosRequest(null, null, "nuevo@mail.com", null, PASSWORD_ACTUAL)))
                    .isInstanceOf(EmailYaRegistradoException.class);
            verify(authService, never()).emitirTokenCliente(any());
            verifyNoInteractions(notificacionRepository);
        }

        @Test
        void cuentaInexistenteResponde404() {
            when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.rectificar(new RectificacionDatosRequest("Otro", null, null, null, null)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(clienteRepository, never()).saveAndFlush(any());
            verifyNoInteractions(notificacionRepository, authService);
        }

        @Test
        void cuentaAnonimizadaResponde404SinModificarla() {
            cliente.setAnonimizado(true);
            clienteBloqueable();

            assertThatThrownBy(() -> service.rectificar(
                    new RectificacionDatosRequest("Otro", null, "x@mail.com", null, PASSWORD_ACTUAL)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            assertThat(cliente.getNombreCompleto()).isEqualTo("Juan Perez");
            verify(clienteRepository, never()).saveAndFlush(any());
            verifyNoInteractions(notificacionRepository, authService);
        }

        // ---- reautenticación del cambio de email (N3) ----

        @Test
        void cambioDeEmailSinPasswordActualResponde400SinConsultarSiElEmailExiste() {
            clienteBloqueable();

            assertThatThrownBy(() -> service.rectificar(
                    new RectificacionDatosRequest(null, null, "nuevo@mail.com", null, null)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(PrivacidadArcoService.CODIGO_PASSWORD_ACTUAL_REQUERIDA);
            assertThatThrownBy(() -> service.rectificar(
                    new RectificacionDatosRequest(null, null, "nuevo@mail.com", null, "   ")))
                    .isInstanceOf(SolicitudInvalidaException.class);
            assertThat(cliente.getEmail()).isEqualTo(EMAIL);
            verify(clienteRepository, never()).saveAndFlush(any());
            verifyNoInteractions(authService, notificacionRepository);
        }

        @Test
        void cambioDeEmailConPasswordIncorrectaResponde403SinRevelarSiElEmailEstaOcupado() {
            clienteBloqueable();

            assertThatThrownBy(() -> service.rectificar(
                    new RectificacionDatosRequest("Juan Ignacio", null, "lucia.fernandez@milo.test", null, "otra")))
                    .isInstanceOf(PasswordActualIncorrectaException.class)
                    .satisfies(e -> {
                        assertThat(((MiloException) e).getStatus().value()).isEqualTo(403);
                        assertThat(((MiloException) e).getCodigo()).isEqualTo(PasswordActualIncorrectaException.CODIGO);
                        assertThat(e.getMessage()).doesNotContain("otra");
                    });
            verify(passwordEncoder).matches("otra", HASH_ORIGINAL);
            // Ni el nombre (que venía en el mismo request) se guarda: la operación es atómica.
            verify(clienteRepository, never()).saveAndFlush(any());
            verifyNoInteractions(authService, notificacionRepository);
        }

        @Test
        void laContrasenaSeVerificaAntesDeConsultarSiElEmailNuevoEstaOcupado() {
            clienteBloqueable();
            when(authService.emailRegistrado("nuevo@mail.com")).thenReturn(true);

            assertThatThrownBy(() -> service.rectificar(
                    new RectificacionDatosRequest(null, null, "nuevo@mail.com", null, PASSWORD_ACTUAL)))
                    .isInstanceOf(EmailYaRegistradoException.class);

            InOrder orden = inOrder(passwordEncoder, authService);
            orden.verify(passwordEncoder).matches(PASSWORD_ACTUAL, HASH_ORIGINAL);
            orden.verify(authService).emailRegistrado("nuevo@mail.com");
        }

        @Test
        void cuentaSinHashNoAceptaNingunaContrasena() {
            cliente.setPasswordHash(null);
            clienteBloqueable();

            assertThatThrownBy(() -> service.rectificar(
                    new RectificacionDatosRequest(null, null, "nuevo@mail.com", null, PASSWORD_ACTUAL)))
                    .isInstanceOf(PasswordActualIncorrectaException.class);
            verify(passwordEncoder, never()).matches(any(), any());
        }

        @Test
        void nombreTelefonoYDniNoPidenContrasena() {
            clienteBloqueable();

            RectificacionDatosResponse r = service.rectificar(
                    new RectificacionDatosRequest("Juan Ignacio", "11 4444-3333", null, "40111222", null));

            assertThat(r.camposModificados()).containsExactly("nombreCompleto", "telefono", "dni");
            verify(passwordEncoder, never()).matches(any(), any());
        }

        @Test
        void elToStringDelRequestNoExponeLaContrasena() {
            assertThat(new RectificacionDatosRequest(null, null, "nuevo@mail.com", null, "S3creta!").toString())
                    .doesNotContain("S3creta!").doesNotContain("nuevo@mail.com").contains("passwordActual=***");
        }
    }

    // ==================================================================
    // Supresión (art. 16) — anonimización irreversible
    // ==================================================================

    @Nested
    @DisplayName("suprimir: confirmación y cuenta")
    class SuprimirPrecondiciones {

        @Test
        void sinConfirmacionResponde400SinTocarNada() {
            assertThatThrownBy(() -> service.suprimir(new SupresionDatosRequest(false, PASSWORD_ACTUAL)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(PrivacidadArcoService.CODIGO_CONFIRMACION_SUPRESION);
            verifyNoInteractions(clienteRepository, turnoRepository, notificacionRepository, clienteNegocioRepository,
                    passwordEncoder);
        }

        @Test
        void confirmacionNulaORequestNuloResponde400() {
            assertThatThrownBy(() -> service.suprimir(new SupresionDatosRequest(null, PASSWORD_ACTUAL)))
                    .isInstanceOf(SolicitudInvalidaException.class);
            assertThatThrownBy(() -> service.suprimir(null))
                    .isInstanceOf(SolicitudInvalidaException.class);
            verifyNoInteractions(clienteRepository, turnoRepository, notificacionRepository, clienteNegocioRepository);
        }

        @Test
        void sinPasswordActualResponde400SinTurnosNiEscrituras() {
            clienteBloqueable();

            assertThatThrownBy(() -> service.suprimir(new SupresionDatosRequest(true, null)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(PrivacidadArcoService.CODIGO_PASSWORD_ACTUAL_REQUERIDA);
            verificarClienteIntacto();
            verifyNoInteractions(turnoRepository, notificacionRepository, clienteNegocioRepository);
            verificarSinEscriturasDeSupresion();
        }

        @Test
        void passwordActualIncorrectaResponde403SinTurnosNiEscrituras() {
            clienteBloqueable();

            assertThatThrownBy(() -> service.suprimir(new SupresionDatosRequest(true, "incorrecta")))
                    .isInstanceOf(PasswordActualIncorrectaException.class)
                    .extracting(e -> ((MiloException) e).getStatus().value()).isEqualTo(403);
            verificarClienteIntacto();
            // Se verifica antes de evaluar los turnos: sin contraseña no se revelan sus códigos (409).
            verifyNoInteractions(turnoRepository, notificacionRepository, clienteNegocioRepository);
            verificarSinEscriturasDeSupresion();
        }

        @Test
        void elToStringDelRequestNoExponeLaContrasena() {
            assertThat(new SupresionDatosRequest(true, "S3creta!").toString())
                    .doesNotContain("S3creta!").contains("passwordActual=***");
        }

        @Test
        void cuentaInexistenteResponde404SinEscrituras() {
            when(clienteRepository.bloquearPorId(cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.suprimir(confirmado())).isInstanceOf(RecursoNoEncontradoException.class);
            verifyNoInteractions(turnoRepository, notificacionRepository, clienteNegocioRepository);
            verificarSinEscriturasDeSupresion();
        }

        @Test
        void cuentaYaAnonimizadaResponde404SinReanonimizar() {
            cliente.setAnonimizado(true);
            cliente.setEmail("anon_" + UUID.randomUUID() + "@milo.local");
            String emailAnonimo = cliente.getEmail();
            clienteBloqueable();

            assertThatThrownBy(() -> service.suprimir(confirmado())).isInstanceOf(RecursoNoEncontradoException.class);
            assertThat(cliente.getEmail()).isEqualTo(emailAnonimo);
            verifyNoInteractions(turnoRepository, notificacionRepository, clienteNegocioRepository);
            verificarSinEscriturasDeSupresion();
        }
    }

    @Nested
    @DisplayName("suprimir: anonimización irreversible (docs/04 §1.5)")
    class SuprimirAnonimizacion {

        @BeforeEach
        void stubs() {
            clienteBloqueable();
            lenient().when(turnoRepository.bloquearNoTerminalesDeCliente(cliente.getId())).thenReturn(List.of());
        }

        @Test
        void debeAplicarLosValoresExactosDelDoc04() {
            service.suprimir(confirmado());

            ArgumentCaptor<Cliente> captor = ArgumentCaptor.forClass(Cliente.class);
            verify(clienteRepository).saveAndFlush(captor.capture());
            Cliente c = captor.getValue();
            assertThat(c.getId()).isEqualTo(cliente.getId());
            assertThat(c.getNombreCompleto()).isEqualTo("Usuario Anonimizado");
            assertThat(c.getEmail()).matches(REGEX_EMAIL_ANONIMO);
            assertThat(c.getTelefono()).isEqualTo("0000000000");
            assertThat(c.getDni()).isNull();
            assertThat(c.isAnonimizado()).isTrue();
        }

        @Test
        void elEmailAnonimoContieneUnUuidValidoYEsDistintoEnCadaSupresion() {
            service.suprimir(confirmado());
            String primero = cliente.getEmail();

            Cliente otro = Fixtures.cliente("Maria Gomez", false);
            otro.setPasswordHash(HASH_ORIGINAL);
            when(authContext.usuarioActual())
                    .thenReturn(new UsuarioAutenticado(otro.getId(), otro.getEmail(), RolSistema.CLIENTE, null));
            when(clienteRepository.bloquearPorId(otro.getId())).thenReturn(Optional.of(otro));
            service.suprimir(confirmado());
            String segundo = otro.getEmail();

            String uuid = primero.substring("anon_".length(), primero.indexOf('@'));
            assertThat(UUID.fromString(uuid).toString()).isEqualTo(uuid);
            assertThat(segundo).matches(REGEX_EMAIL_ANONIMO).isNotEqualTo(primero);
        }

        @Test
        void conservaConsentimientoYFechaDeAltaComoRegistroDeLaOperacion() {
            OffsetDateTime consentimiento = cliente.getFechaConsentimiento();

            service.suprimir(confirmado());

            assertThat(cliente.getFechaConsentimiento()).isEqualTo(consentimiento);
            assertThat(cliente.isAceptoLey25326()).isTrue();
        }

        @Test
        void noQuedaNingunDatoPersonalOriginalEnLaEntidad() {
            service.suprimir(confirmado());

            String volcado = String.join("|", cliente.getNombreCompleto(), cliente.getEmail(), cliente.getTelefono(),
                    String.valueOf(cliente.getDni()), cliente.getPasswordHash());
            assertThat(volcado).doesNotContain("Juan").doesNotContain("Perez").doesNotContain(EMAIL)
                    .doesNotContain(TELEFONO).doesNotContain(DNI).doesNotContain(HASH_ORIGINAL);
        }

        @Test
        void passwordSeReemplazaPorElHashDeUnSecretoAleatorioDescartado() {
            service.suprimir(confirmado());

            ArgumentCaptor<String> secreto = ArgumentCaptor.forClass(String.class);
            verify(passwordEncoder).encode(secreto.capture());
            assertThat(secreto.getValue()).hasSizeGreaterThanOrEqualTo(43); // 32 bytes en Base64
            assertThat(cliente.getPasswordHash()).isEqualTo("$2a$10$nuevo:" + secreto.getValue())
                    .isNotEqualTo(HASH_ORIGINAL);
        }

        @Test
        void elSecretoDescartableEsDistintoEnCadaSupresion() {
            service.suprimir(confirmado());
            Cliente otro = Fixtures.cliente("Maria Gomez", false);
            otro.setPasswordHash(HASH_ORIGINAL);
            when(authContext.usuarioActual())
                    .thenReturn(new UsuarioAutenticado(otro.getId(), otro.getEmail(), RolSistema.CLIENTE, null));
            when(clienteRepository.bloquearPorId(otro.getId())).thenReturn(Optional.of(otro));
            service.suprimir(confirmado());

            ArgumentCaptor<String> secretos = ArgumentCaptor.forClass(String.class);
            verify(passwordEncoder, org.mockito.Mockito.times(2)).encode(secretos.capture());
            assertThat(secretos.getAllValues().get(0)).isNotEqualTo(secretos.getAllValues().get(1));
        }

        @Test
        void conBcryptRealLaContrasenaPreviaDejaDeServirYElHashEsInutilizable() {
            BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(4);
            String passwordPrevia = PASSWORD_ACTUAL;
            cliente.setPasswordHash(bcrypt.encode(passwordPrevia));
            PrivacidadArcoService conBcrypt = nuevoService(bcrypt);

            conBcrypt.suprimir(confirmado());

            assertThat(cliente.getPasswordHash()).startsWith("$2");
            assertThat(bcrypt.matches(passwordPrevia, cliente.getPasswordHash())).isFalse();
            assertThat(bcrypt.matches("", cliente.getPasswordHash())).isFalse();
            assertThat(bcrypt.matches("Usuario Anonimizado", cliente.getPasswordHash())).isFalse();
        }

        @Test
        void anonimizacionEsIrreversibleUnSegundoIntentoResponde404YNoRestauraNada() {
            service.suprimir(confirmado());
            String emailAnonimo = cliente.getEmail();
            String hashAnonimo = cliente.getPasswordHash();
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.suprimir(confirmado())).isInstanceOf(RecursoNoEncontradoException.class);
            assertThatThrownBy(() -> service.rectificar(new RectificacionDatosRequest("Juan Perez", TELEFONO, EMAIL, null, PASSWORD_ACTUAL)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            assertThatThrownBy(() -> service.exportar()).isInstanceOf(RecursoNoEncontradoException.class);

            assertThat(cliente.getNombreCompleto()).isEqualTo("Usuario Anonimizado");
            assertThat(cliente.getEmail()).isEqualTo(emailAnonimo);
            assertThat(cliente.getPasswordHash()).isEqualTo(hashAnonimo);
            verify(clienteRepository, org.mockito.Mockito.times(1)).saveAndFlush(any());
        }

        @Test
        void notificacionesSeDisocianConDestinatarioAnonimoYCuerpoNeutro() {
            when(notificacionRepository.disociarDeCliente(eq(cliente.getId()), eq(EMAIL), anyString(), anyString()))
                    .thenReturn(4);

            SupresionDatosResponse r = service.suprimir(confirmado());

            ArgumentCaptor<String> destinatario = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<String> cuerpo = ArgumentCaptor.forClass(String.class);
            verify(notificacionRepository).disociarDeCliente(eq(cliente.getId()), eq(EMAIL), destinatario.capture(),
                    cuerpo.capture());
            assertThat(destinatario.getValue()).isEqualTo(cliente.getEmail()).matches(REGEX_EMAIL_ANONIMO);
            assertThat(cuerpo.getValue()).isEqualTo(PrivacidadArcoService.CUERPO_NOTIFICACION_SUPRIMIDA)
                    .doesNotContain("Juan").doesNotContain(EMAIL).doesNotContain(TELEFONO);
            assertThat(r.notificacionesDisociadas()).isEqualTo(4);
            verify(notificacionRepository, never()).deleteAll();
            verify(notificacionRepository, never()).deleteAll(any());
            verify(notificacionRepository, never()).delete(any());
        }

        @Test
        void elEmailAnteriorSeNormalizaParaDisociarNotificaciones() {
            cliente.setEmail(" Juan.PEREZ@cliente.test");

            service.suprimir(confirmado());

            verify(notificacionRepository).disociarDeCliente(eq(cliente.getId()), eq(EMAIL), anyString(), anyString());
        }

        @Test
        void notasInternasSeBorranEnTodosSusVinculosYLosVinculosSeConservan() {
            when(clienteNegocioRepository.limpiarNotasDeCliente(cliente.getId())).thenReturn(2);

            SupresionDatosResponse r = service.suprimir(confirmado());

            verify(clienteNegocioRepository).limpiarNotasDeCliente(cliente.getId());
            verify(clienteNegocioRepository, never()).deleteAll(any());
            verify(clienteNegocioRepository, never()).delete(any());
            assertThat(r.vinculosConservados()).isEqualTo(2);
        }

        @Test
        void comprobantesDeTransferenciaSeNeutralizan() {
            when(turnoRepository.disociarComprobantesDeCliente(cliente.getId(), PagoSimuladoService.PREFIJO_COMPROBANTE))
                    .thenReturn(1);

            service.suprimir(confirmado());

            verify(turnoRepository).disociarComprobantesDeCliente(cliente.getId(),
                    PagoSimuladoService.PREFIJO_COMPROBANTE);
        }

        @Test
        void losDatosDerivadosSeDisocianDespuesDeAnonimizarAlTitular() {
            service.suprimir(confirmado());

            InOrder orden = inOrder(clienteRepository, turnoRepository, notificacionRepository,
                    clienteNegocioRepository);
            orden.verify(clienteRepository).bloquearPorId(cliente.getId());
            orden.verify(turnoRepository).bloquearNoTerminalesDeCliente(cliente.getId());
            orden.verify(clienteRepository).saveAndFlush(cliente);
            orden.verify(turnoRepository).disociarComprobantesDeCliente(any(), any());
            orden.verify(notificacionRepository).disociarDeCliente(any(), any(), any(), any());
            orden.verify(clienteNegocioRepository).limpiarNotasDeCliente(any());
        }

        @Test
        void turnosYMontosSeConservanComoRegistroContable() {
            when(turnoRepository.countByClienteId(cliente.getId())).thenReturn(7L);

            SupresionDatosResponse r = service.suprimir(confirmado());

            assertThat(r.turnosConservados()).isEqualTo(7L);
            verify(turnoRepository, never()).deleteAll();
            verify(turnoRepository, never()).deleteAll(any());
            verify(turnoRepository, never()).delete(any());
            verify(turnoRepository, never()).deleteById(any());
        }

        @Test
        void laRespuestaNoContieneDatosPersonales() {
            SupresionDatosResponse r = service.suprimir(confirmado());

            assertThat(r.suprimidoEn()).isEqualTo(AHORA);
            assertThat(r.toString()).doesNotContain("Juan").doesNotContain(EMAIL).doesNotContain(TELEFONO)
                    .doesNotContain(DNI).doesNotContain("anon_");
        }
    }

    @Nested
    @DisplayName("suprimir: turnos activos y checkouts")
    class SuprimirTurnos {

        @BeforeEach
        void stubs() {
            clienteBloqueable();
        }

        @Test
        void turnoEnCursoBloqueaCon409SinModificarNada() {
            Turno enCurso = turno(HOY, "09:30", "10:30", EstadoTurno.EN_CURSO);
            noTerminales(enCurso);

            assertThatThrownBy(() -> service.suprimir(confirmado()))
                    .isInstanceOf(ConflictoException.class)
                    .satisfies(e -> {
                        assertThat(((MiloException) e).getCodigo())
                                .isEqualTo(PrivacidadArcoService.CODIGO_SUPRESION_CON_TURNOS_ACTIVOS)
                                .isEqualTo("SUPRESION_CON_TURNOS_ACTIVOS");
                        assertThat(((MiloException) e).getStatus().value()).isEqualTo(409);
                        assertThat(e.getMessage()).contains(enCurso.getCodigoReserva());
                    });
            verificarClienteIntacto();
            verificarSinEscriturasDeSupresion();
        }

        @Test
        void confirmadoFuturoBloqueaCon409() {
            noTerminales(turno(HOY.plusDays(3), "10:00", "11:00", EstadoTurno.CONFIRMADO));

            assertThatThrownBy(() -> service.suprimir(confirmado()))
                    .isInstanceOf(ConflictoException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(PrivacidadArcoService.CODIGO_SUPRESION_CON_TURNOS_ACTIVOS);
            verificarClienteIntacto();
            verificarSinEscriturasDeSupresion();
        }

        @Test
        void confirmadoQueEmpezoPeroNoTerminoBloquea() {
            noTerminales(turno(HOY, "09:30", "10:30", EstadoTurno.CONFIRMADO));

            assertThatThrownBy(() -> service.suprimir(confirmado())).isInstanceOf(ConflictoException.class);
            verificarSinEscriturasDeSupresion();
        }

        @Test
        void confirmadoEnEsperaDeDecisionTrasEmergenciaBloquea() {
            Turno enEspera = turno(HOY.plusDays(1), "10:00", "11:00", EstadoTurno.CONFIRMADO);
            enEspera.setCanceladoPor(CanceladoPor.EMPLEADO);
            enEspera.setMotivoCancelacion("Corte de luz en el local");
            noTerminales(enEspera);

            assertThatThrownBy(() -> service.suprimir(confirmado()))
                    .isInstanceOf(ConflictoException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(PrivacidadArcoService.CODIGO_SUPRESION_CON_TURNOS_ACTIVOS);
            assertThat(enEspera.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            verificarSinEscriturasDeSupresion();
        }

        @Test
        void elConflictoListaTodosLosCodigosBloqueantesOrdenadosYNoCancelaLosCheckouts() {
            Turno a = turno(HOY.plusDays(2), "10:00", "11:00", EstadoTurno.CONFIRMADO);
            a.setCodigoReserva("TRN-ZZZ999");
            Turno b = turno(HOY, "09:30", "10:30", EstadoTurno.EN_CURSO);
            b.setCodigoReserva("TRN-AAA111");
            Turno checkout = turno(HOY.plusDays(4), "10:00", "11:00", EstadoTurno.PENDIENTE_PAGO);
            checkout.setBloqueoExpiraEn(AHORA.plusMinutes(10));
            noTerminales(a, checkout, b);

            assertThatThrownBy(() -> service.suprimir(confirmado()))
                    .isInstanceOf(ConflictoException.class)
                    .hasMessageContaining("TRN-AAA111, TRN-ZZZ999");
            assertThat(checkout.getEstado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            assertThat(checkout.getCanceladoPor()).isNull();
            verificarSinEscriturasDeSupresion();
        }

        @Test
        void confirmadoYaPasadoNoBloqueaYSeConservaIntacto() {
            Turno pasado = turno(HOY.minusDays(2), "10:00", "11:00", EstadoTurno.CONFIRMADO);
            pasado.setMetodoPago(MetodoPago.MERCADO_PAGO);
            noTerminales(pasado);

            service.suprimir(confirmado());

            assertThat(pasado.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            assertThat(pasado.getMontoArs()).isEqualByComparingTo("28500.00");
            assertThat(pasado.getMetodoPago()).isEqualTo(MetodoPago.MERCADO_PAGO);
            assertThat(pasado.getCanceladoPor()).isNull();
            assertThat(cliente.isAnonimizado()).isTrue();
            verify(turnoRepository, never()).saveAll(any());
        }

        @Test
        void confirmadoQueTerminaExactamenteAhoraNoBloquea() {
            noTerminales(turno(HOY, "09:00", "10:00", EstadoTurno.CONFIRMADO));

            service.suprimir(confirmado());

            assertThat(cliente.isAnonimizado()).isTrue();
        }

        @Test
        void confirmadoQueTerminaUnMinutoDespuesBloquea() {
            noTerminales(turno(HOY, "09:01", "10:01", EstadoTurno.CONFIRMADO));

            assertThatThrownBy(() -> service.suprimir(confirmado())).isInstanceOf(ConflictoException.class);
        }

        @Test
        @SuppressWarnings("unchecked")
        void checkoutsPendientesVigentesYVencidosSeCancelanEnLaMismaOperacion() {
            Turno vigente = turno(HOY.plusDays(3), "10:00", "11:00", EstadoTurno.PENDIENTE_PAGO);
            vigente.setBloqueoExpiraEn(AHORA.plusMinutes(10));
            Turno vencido = turno(HOY.plusDays(4), "12:00", "13:00", EstadoTurno.PENDIENTE_PAGO);
            vencido.setBloqueoExpiraEn(AHORA.minusMinutes(1));
            noTerminales(vigente, vencido);

            SupresionDatosResponse r = service.suprimir(confirmado());

            assertThat(vigente.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(vigente.getCanceladoPor()).isEqualTo(CanceladoPor.CLIENTE);
            assertThat(vigente.getMotivoCancelacion()).isEqualTo(CancelacionService.MOTIVO_CLIENTE_SIN_PAGO);
            assertThat(vigente.isReembolsado()).isFalse();
            assertThat(vencido.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(vencido.getCanceladoPor()).isEqualTo(CanceladoPor.SISTEMA_EXPIRACION);
            assertThat(vencido.getMotivoCancelacion()).isEqualTo(TurnoService.MOTIVO_EXPIRACION);
            assertThat(vencido.isReembolsado()).isFalse();
            assertThat(r.checkoutsCancelados()).isEqualTo(2);
            ArgumentCaptor<Collection<Turno>> guardados = ArgumentCaptor.forClass(Collection.class);
            verify(turnoRepository).saveAll(guardados.capture());
            assertThat(guardados.getValue()).containsExactlyInAnyOrder(vigente, vencido);
            assertThat(cliente.isAnonimizado()).isTrue();
        }

        @Test
        void checkoutCuyoBloqueoVenceEnEsteMismoInstanteCuentaComoVigente() {
            Turno limite = turno(HOY.plusDays(3), "10:00", "11:00", EstadoTurno.PENDIENTE_PAGO);
            limite.setBloqueoExpiraEn(AHORA);
            noTerminales(limite);

            service.suprimir(confirmado());

            assertThat(limite.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
            assertThat(limite.getCanceladoPor()).isEqualTo(CanceladoPor.CLIENTE);
        }

        @Test
        void checkoutsSeCancelanAntesDeAnonimizarAlTitular() {
            Turno checkout = turno(HOY.plusDays(3), "10:00", "11:00", EstadoTurno.PENDIENTE_PAGO);
            checkout.setBloqueoExpiraEn(AHORA.plusMinutes(5));
            noTerminales(checkout);

            service.suprimir(confirmado());

            InOrder orden = inOrder(turnoRepository, clienteRepository);
            orden.verify(turnoRepository).saveAll(any());
            orden.verify(clienteRepository).saveAndFlush(cliente);
        }

        @Test
        void sinCheckoutsNoSeLlamaASaveAll() {
            noTerminales();

            SupresionDatosResponse r = service.suprimir(confirmado());

            assertThat(r.checkoutsCancelados()).isZero();
            verify(turnoRepository, never()).saveAll(any());
        }
    }

    // ==================================================================
    // Logs sin datos personales
    // ==================================================================

    @Nested
    @DisplayName("Logs sin email, teléfono ni DNI")
    class LogsSinDatosPersonales {

        private Logger logger;
        private ListAppender<ILoggingEvent> appender;
        private Level nivelAnterior;

        @BeforeEach
        void adjuntarAppender() {
            logger = (Logger) LoggerFactory.getLogger(PrivacidadArcoService.class);
            nivelAnterior = logger.getLevel();
            logger.setLevel(Level.TRACE);
            appender = new ListAppender<>();
            appender.start();
            logger.addAppender(appender);
        }

        @AfterEach
        void quitarAppender() {
            logger.detachAppender(appender);
            logger.setLevel(nivelAnterior);
        }

        private List<String> mensajes() {
            List<String> salida = new ArrayList<>();
            for (ILoggingEvent e : appender.list) {
                salida.add(e.getFormattedMessage());
                if (e.getArgumentArray() != null) {
                    for (Object arg : e.getArgumentArray()) {
                        salida.add(String.valueOf(arg));
                    }
                }
            }
            return salida;
        }

        private void sinDatosPersonales(String... datos) {
            assertThat(appender.list).isNotEmpty();
            for (String m : mensajes()) {
                for (String dato : datos) {
                    assertThat(m.toLowerCase(Locale.ROOT)).as("log: %s", m).doesNotContain(dato.toLowerCase(Locale.ROOT));
                }
            }
        }

        @Test
        void exportarNoLogueaDatosPersonalesNiNotasInternas() {
            when(clienteRepository.findByIdAndAnonimizadoFalse(cliente.getId())).thenReturn(Optional.of(cliente));
            when(clienteNegocioRepository.findVinculosDeCliente(cliente.getId()))
                    .thenReturn(List.of(Fixtures.vinculo(cliente, negocio, NOTAS)));

            service.exportar();

            sinDatosPersonales(EMAIL, TELEFONO, DNI, "lavanda");
        }

        @Test
        void rectificarNoLogueaNiElEmailAnteriorNiElNuevoNiElTelefono() {
            clienteBloqueable();
            when(authService.emailRegistrado("juan.nuevo@mail.com")).thenReturn(false);

            service.rectificar(new RectificacionDatosRequest("Juan Ignacio", "11 4444-3333", "juan.nuevo@mail.com", null, PASSWORD_ACTUAL));

            sinDatosPersonales(EMAIL, "juan.nuevo@mail.com", TELEFONO, "11 4444-3333", DNI);
        }

        @Test
        void suprimirNoLogueaNiLosDatosOriginalesNiElEmailAnonimo() {
            clienteBloqueable();
            noTerminales();

            service.suprimir(confirmado());

            sinDatosPersonales(EMAIL, TELEFONO, DNI, cliente.getEmail());
        }
    }

    // ==================================================================
    // Escenario obligatorio docs/06: registro sin consentimiento
    // ==================================================================

    @Nested
    @DisplayName("Consentimiento Ley 25.326 en el registro (docs/06 Paso 3)")
    class ConsentimientoEnRegistro {

        @Mock private OwnerRepository ownerRepository;
        @Mock private UsuarioNegocioRepository usuarioNegocioRepository;
        @Mock private JwtService jwtService;

        @Test
        void registroSinAceptarLaLey25326EsRechazadoSinCrearCuenta() {
            AuthService auth = new AuthService(ownerRepository, usuarioNegocioRepository, clienteRepository,
                    passwordEncoder, jwtService, mock(LimitesDeIntentos.class), CLOCK);
            RegistroClienteRequest sinConsentimiento = new RegistroClienteRequest("Juan Perez", EMAIL, TELEFONO, DNI,
                    "Milo2026!", false);

            assertThatThrownBy(() -> auth.registrarCliente(sinConsentimiento))
                    .isInstanceOf(ConsentimientoRequeridoException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(ConsentimientoRequeridoException.CODIGO);
            verify(clienteRepository, never()).saveAndFlush(any());
            verify(clienteRepository, never()).save(any());
            verify(passwordEncoder, never()).encode(any());
            verifyNoInteractions(jwtService);
        }
    }

    // ==================================================================
    // Regla pura de bloqueo
    // ==================================================================

    @Nested
    @DisplayName("bloqueaSupresion")
    class BloqueaSupresion {

        @Test
        void soloEnCursoYConfirmadoNoTerminadoBloquean() {
            java.time.Instant ahora = CLOCK.instant();
            assertThat(PrivacidadArcoService.bloqueaSupresion(
                    turno(HOY.plusDays(1), "10:00", "11:00", EstadoTurno.PENDIENTE_PAGO), ahora)).isFalse();
            assertThat(PrivacidadArcoService.bloqueaSupresion(
                    turno(HOY.minusDays(1), "10:00", "11:00", EstadoTurno.EN_CURSO), ahora)).isTrue();
            assertThat(PrivacidadArcoService.bloqueaSupresion(
                    turno(HOY.plusDays(1), "10:00", "11:00", EstadoTurno.CONFIRMADO), ahora)).isTrue();
            assertThat(PrivacidadArcoService.bloqueaSupresion(
                    turno(HOY.minusDays(1), "10:00", "11:00", EstadoTurno.CONFIRMADO), ahora)).isFalse();
            for (EstadoTurno terminal : List.of(EstadoTurno.FINALIZADO, EstadoTurno.CANCELADO,
                    EstadoTurno.REPROGRAMADO)) {
                assertThat(PrivacidadArcoService.bloqueaSupresion(
                        turno(HOY.plusDays(1), "10:00", "11:00", terminal), ahora)).as(terminal.name()).isFalse();
            }
        }
    }

    // ==================================================================
    // Rectificación del DNI
    // ==================================================================

    @Nested
    @DisplayName("rectificar: DNI")
    class RectificarDni {

        @Test
        void debeRectificarElDniSinEmitirTokenNiReasignarNotificaciones() {
            clienteBloqueable();

            RectificacionDatosResponse r = service.rectificar(new RectificacionDatosRequest(null, null, null, "40111222", null));

            ArgumentCaptor<Cliente> captor = ArgumentCaptor.forClass(Cliente.class);
            verify(clienteRepository).saveAndFlush(captor.capture());
            assertThat(captor.getValue().getDni()).isEqualTo("40111222");
            assertThat(r.camposModificados()).containsExactly("dni");
            assertThat(r.datos().dni()).isEqualTo("40111222");
            assertThat(r.emailModificado()).isFalse();
            assertThat(r.nuevaSesion()).isNull();
            verify(authService, never()).emitirTokenCliente(any());
            verifyNoInteractions(notificacionRepository);
        }

        @Test
        void unDniDe7DigitosTambienEsValido() {
            clienteBloqueable();

            service.rectificar(new RectificacionDatosRequest(null, null, null, "9876543", null));

            assertThat(cliente.getDni()).isEqualTo("9876543");
        }

        @Test
        void clienteSinDniPuedeInformarloPorPrimeraVez() {
            cliente.setDni(null);
            clienteBloqueable();

            RectificacionDatosResponse r = service.rectificar(new RectificacionDatosRequest(null, null, null, "40111222", null));

            assertThat(r.camposModificados()).containsExactly("dni");
            assertThat(cliente.getDni()).isEqualTo("40111222");
        }

        @Test
        void cadenaVaciaQuitaElDniOpcional() {
            clienteBloqueable();

            RectificacionDatosResponse r = service.rectificar(new RectificacionDatosRequest(null, null, null, "", null));

            assertThat(cliente.getDni()).isNull();
            assertThat(r.camposModificados()).containsExactly("dni");
            assertThat(r.datos().dni()).isNull();
            verify(clienteRepository).saveAndFlush(cliente);
        }

        @Test
        void quitarUnDniQueNoExisteNoEsUnCambio() {
            cliente.setDni(null);
            clienteBloqueable();

            RectificacionDatosResponse r = service.rectificar(new RectificacionDatosRequest(null, null, null, "", null));

            assertThat(r.camposModificados()).isEmpty();
            verify(clienteRepository, never()).saveAndFlush(any());
        }

        @Test
        void dniNuloNoModificaElActual() {
            clienteBloqueable();

            service.rectificar(new RectificacionDatosRequest("Juan Ignacio", null, null, null, null));

            assertThat(cliente.getDni()).isEqualTo(DNI);
        }

        @Test
        void mismoDniQueElActualNoGuardaYResponde200() {
            clienteBloqueable();

            RectificacionDatosResponse r = service.rectificar(new RectificacionDatosRequest(null, null, null, DNI, null));

            assertThat(r.camposModificados()).isEmpty();
            assertThat(r.datos().dni()).isEqualTo(DNI);
            verify(clienteRepository, never()).saveAndFlush(any());
        }

        @Test
        void todosLosValoresIdenticosIncluidoElDniRespondenSinCambiosNiErrores() {
            clienteBloqueable();

            RectificacionDatosResponse r = service.rectificar(
                    new RectificacionDatosRequest("Juan Perez", TELEFONO, EMAIL, DNI, PASSWORD_ACTUAL));

            assertThat(r.camposModificados()).isEmpty();
            assertThat(r.emailModificado()).isFalse();
            assertThat(r.nuevaSesion()).isNull();
            verify(clienteRepository, never()).saveAndFlush(any());
            verify(authService, never()).emailRegistrado(any());
            verifyNoInteractions(notificacionRepository);
        }

        @Test
        void soloElDniInformadoCuentaComoDatoParaRectificar() {
            assertThat(new RectificacionDatosRequest(null, null, null, "40111222", null).isAlgunDatoInformado()).isTrue();
            assertThat(new RectificacionDatosRequest(null, null, null, "", null).isAlgunDatoInformado()).isTrue();
            assertThat(new RectificacionDatosRequest(null, null, null, null, null).isAlgunDatoInformado()).isFalse();
        }

        @Test
        void dniConFormatoInvalidoResponde400SinGuardarAunqueElDtoNoSeHayaValidado() {
            clienteBloqueable();
            for (String invalido : List.of("30.123.456", "123456", "123456789", "30l23456", "DNI30123456")) {
                assertThatThrownBy(() -> service.rectificar(new RectificacionDatosRequest(null, null, null, invalido, null)))
                        .as(invalido)
                        .isInstanceOf(SolicitudInvalidaException.class)
                        .extracting(e -> ((MiloException) e).getCodigo())
                        .isEqualTo(PrivacidadArcoService.CODIGO_DNI_INVALIDO);
            }
            assertThat(cliente.getDni()).isEqualTo(DNI);
            verify(clienteRepository, never()).saveAndFlush(any());
        }

        @Test
        void sinRestriccionDeUnicidadUnFalloDeIntegridadSinCambioDeEmailNoSeDisfrazaDeEmailDuplicado() {
            clienteBloqueable();
            DataIntegrityViolationException violacion = new DataIntegrityViolationException("ck_x");
            when(clienteRepository.saveAndFlush(any(Cliente.class))).thenThrow(violacion);

            assertThatThrownBy(() -> service.rectificar(new RectificacionDatosRequest(null, null, null, "40111222", null)))
                    .isSameAs(violacion);
            verify(authService, never()).emitirTokenCliente(any());
        }

        @Test
        void dniYEmailJuntosSeAplicanEnLaMismaOperacion() {
            clienteBloqueable();
            when(authService.emailRegistrado("juan.nuevo@mail.com")).thenReturn(false);
            when(authService.emitirTokenCliente(cliente)).thenReturn(mock(AuthResponse.class));

            RectificacionDatosResponse r = service.rectificar(
                    new RectificacionDatosRequest(null, null, "juan.nuevo@mail.com", "40111222", PASSWORD_ACTUAL));

            assertThat(r.camposModificados()).containsExactly("dni", "email");
            assertThat(cliente.getDni()).isEqualTo("40111222");
            assertThat(cliente.getEmail()).isEqualTo("juan.nuevo@mail.com");
            assertThat(r.emailModificado()).isTrue();
        }

        @Test
        void elToStringDelRequestNoExponeElDni() {
            assertThat(new RectificacionDatosRequest(null, null, null, "40111222", null).toString())
                    .doesNotContain("40111222").contains("dni=***");
        }

        @Test
        void rectificarElDniNoLoLoguea() {
            Logger logger = (Logger) LoggerFactory.getLogger(PrivacidadArcoService.class);
            Level nivelAnterior = logger.getLevel();
            logger.setLevel(Level.TRACE);
            ListAppender<ILoggingEvent> appender = new ListAppender<>();
            appender.start();
            logger.addAppender(appender);
            try {
                clienteBloqueable();
                service.rectificar(new RectificacionDatosRequest(null, null, null, "40111222", null));

                assertThat(appender.list).isNotEmpty().allSatisfy(e -> assertThat(e.getFormattedMessage())
                        .doesNotContain("40111222").doesNotContain(DNI));
            } finally {
                logger.detachAppender(appender);
                logger.setLevel(nivelAnterior);
            }
        }
    }

    // ==================================================================
    // Supresión: motivos de cancelación (texto libre)
    // ==================================================================

    @Nested
    @DisplayName("suprimir: motivo de cancelación")
    class SuprimirMotivosDeCancelacion {

        @BeforeEach
        void stubs() {
            clienteBloqueable();
            lenient().when(turnoRepository.bloquearNoTerminalesDeCliente(cliente.getId())).thenReturn(List.of());
        }

        private Turno canceladoPor(CanceladoPor por, String motivo) {
            Turno t = turno(HOY.minusDays(5), "10:00", "11:00", EstadoTurno.CANCELADO);
            t.setMetodoPago(MetodoPago.MERCADO_PAGO);
            t.setCanceladoPor(por);
            t.setMotivoCancelacion(motivo);
            t.setReembolsado(por != CanceladoPor.CLIENTE);
            return t;
        }

        @Test
        @SuppressWarnings("unchecked")
        void losMotivosEscritosPorElClienteSeReemplazanPorUnTextoNeutroConservandoLosDelSistema() {
            when(turnoRepository.disociarMotivosEscritosPorCliente(eq(cliente.getId()), anyString(), any()))
                    .thenReturn(2);

            service.suprimir(confirmado());

            ArgumentCaptor<Collection<String>> textos = ArgumentCaptor.forClass(Collection.class);
            verify(turnoRepository).disociarMotivosEscritosPorCliente(eq(cliente.getId()),
                    eq(PrivacidadArcoService.MOTIVO_SUPRIMIDO), textos.capture());
            assertThat(textos.getValue()).containsExactlyInAnyOrder(CancelacionService.MOTIVO_CLIENTE_CON_PAGO,
                    CancelacionService.MOTIVO_CLIENTE_SIN_PAGO, TurnoService.MOTIVO_EXPIRACION);
            assertThat(PrivacidadArcoService.MOTIVO_SUPRIMIDO).isEqualTo("[suprimido por solicitud ARCO]");
        }

        @Test
        void losMotivosDelNegocioPierdenLosIdentificadoresDelTitularPeroNoSeVacian() {
            Turno emergencia = canceladoPor(CanceladoPor.EMPLEADO,
                    "Juan Perez avisó al " + TELEFONO + " (DNI " + DNI + ", " + EMAIL + "). Corte de luz en el local.");
            Turno admin = canceladoPor(CanceladoPor.ADMIN, "Se reprograma: el sr. PEREZ pidió otro día.");
            when(turnoRepository.findConMotivoDelNegocioDeCliente(cliente.getId()))
                    .thenReturn(List.of(emergencia, admin));

            service.suprimir(confirmado());

            assertThat(emergencia.getMotivoCancelacion()).isEqualTo("[dato suprimido] avisó al [dato suprimido] "
                    + "(DNI [dato suprimido], [dato suprimido]). Corte de luz en el local.");
            assertThat(admin.getMotivoCancelacion()).isEqualTo("Se reprograma: el sr. [dato suprimido] pidió otro día.");
            ArgumentCaptor<List<Turno>> guardados = listaCaptor();
            verify(turnoRepository).saveAll(guardados.capture());
            assertThat(guardados.getValue()).containsExactly(emergencia, admin);
            // Solo cambia el motivo: el registro contable queda intacto.
            assertThat(emergencia.getCanceladoPor()).isEqualTo(CanceladoPor.EMPLEADO);
            assertThat(emergencia.isReembolsado()).isTrue();
            assertThat(emergencia.getMontoArs()).isEqualByComparingTo("28500.00");
        }

        @Test
        void unMotivoDelNegocioSinDatosDelTitularNoSeGuarda() {
            Turno sinDatos = canceladoPor(CanceladoPor.EMPLEADO, "Corte de luz en el local.");
            when(turnoRepository.findConMotivoDelNegocioDeCliente(cliente.getId())).thenReturn(List.of(sinDatos));

            service.suprimir(confirmado());

            assertThat(sinDatos.getMotivoCancelacion()).isEqualTo("Corte de luz en el local.");
            verify(turnoRepository, never()).saveAll(any());
        }

        @Test
        void losMotivosSeDepuranConLosDatosOriginalesAntesDeLosBulkUpdates() {
            Turno emergencia = canceladoPor(CanceladoPor.EMPLEADO, "Avisamos a Juan Perez.");
            when(turnoRepository.findConMotivoDelNegocioDeCliente(cliente.getId())).thenReturn(List.of(emergencia));

            service.suprimir(confirmado());

            assertThat(emergencia.getMotivoCancelacion()).isEqualTo("Avisamos a [dato suprimido].");
            InOrder orden = inOrder(clienteRepository, turnoRepository, notificacionRepository);
            orden.verify(clienteRepository).saveAndFlush(cliente);
            orden.verify(turnoRepository).findConMotivoDelNegocioDeCliente(cliente.getId());
            orden.verify(turnoRepository).saveAll(any());
            orden.verify(turnoRepository).disociarMotivosEscritosPorCliente(any(), any(), any());
            orden.verify(turnoRepository).disociarComprobantesDeCliente(any(), any());
            orden.verify(notificacionRepository).disociarDeCliente(any(), any(), any(), any());
        }

        @Test
        void siLaSupresionSeBloqueaNoSeTocaNingunMotivo() {
            Turno futuro = turno(HOY.plusDays(2), "10:00", "11:00", EstadoTurno.CONFIRMADO);
            when(turnoRepository.bloquearNoTerminalesDeCliente(cliente.getId())).thenReturn(List.of(futuro));

            assertThatThrownBy(() -> service.suprimir(confirmado())).isInstanceOf(ConflictoException.class);

            verify(turnoRepository, never()).findConMotivoDelNegocioDeCliente(any());
            verify(turnoRepository, never()).disociarMotivosEscritosPorCliente(any(), any(), any());
        }

        @Test
        void losLogsNoContienenElMotivoNiLosIdentificadores() {
            Logger logger = (Logger) LoggerFactory.getLogger(PrivacidadArcoService.class);
            Level nivelAnterior = logger.getLevel();
            logger.setLevel(Level.TRACE);
            ListAppender<ILoggingEvent> appender = new ListAppender<>();
            appender.start();
            logger.addAppender(appender);
            try {
                when(turnoRepository.findConMotivoDelNegocioDeCliente(cliente.getId())).thenReturn(
                        List.of(canceladoPor(CanceladoPor.EMPLEADO, "Juan Perez avisó por la mañana.")));

                service.suprimir(confirmado());

                assertThat(appender.list).isNotEmpty().allSatisfy(e -> assertThat(e.getFormattedMessage())
                        .doesNotContain("Juan").doesNotContain("avisó"));
            } finally {
                logger.detachAppender(appender);
                logger.setLevel(nivelAnterior);
            }
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private ArgumentCaptor<List<Turno>> listaCaptor() {
            return (ArgumentCaptor) ArgumentCaptor.forClass(List.class);
        }
    }

    // ==================================================================
    // Depuración de identificadores (función pura)
    // ==================================================================

    @Nested
    @DisplayName("suprimirIdentificadores / identificadoresPersonales")
    class DepuracionDeIdentificadores {

        @Test
        void primeroEmailTelefonoYDniLuegoNombreCompletoYSusPartesLargasDeMayorAMenor() {
            Cliente c = Fixtures.cliente("Ana María de la Peña", false);
            c.setTelefono("+54 9 11 6000-0001");
            c.setDni("30111222");

            List<String> ids = PrivacidadArcoService.identificadoresPersonales(c);

            assertThat(ids).containsExactly(c.getEmail(), "+54 9 11 6000-0001", "30111222", "Ana María de la Peña",
                    "María", "Peña", "Ana");
        }

        @Test
        void sinDniNiNombreNoAgregaVacios() {
            Cliente c = Fixtures.cliente("Flor", false);
            c.setDni(null);
            c.setNombreCompleto("   ");

            assertThat(PrivacidadArcoService.identificadoresPersonales(c)).containsExactly(c.getEmail(), c.getTelefono());
        }

        @Test
        void reemplazaSinDistinguirMayusculasYSoloPalabrasCompletas() {
            List<String> ids = List.of("María Peña", "María", "Peña", "Ana");

            assertThat(PrivacidadArcoService.suprimirIdentificadores("MARÍA PEÑA llamó; peña confirmó. Banana.", ids))
                    .isEqualTo("[dato suprimido] llamó; [dato suprimido] confirmó. Banana.");
        }

        @Test
        void losMetacaracteresDeRegexSeTratanLiteralmente() {
            List<String> ids = List.of("juan.perez+promo@mail.com", "+54 (11) 6000-0001");

            assertThat(PrivacidadArcoService.suprimirIdentificadores(
                    "Mail juan.perez+promo@mail.com, tel +54 (11) 6000-0001. juanXperez+promo@mail.com", ids))
                    .isEqualTo("Mail [dato suprimido], tel [dato suprimido]. juanXperez+promo@mail.com");
        }

        @Test
        void unaParteDelNombreContenidaEnElEmailNoImpideSuprimirElEmailCompleto() {
            Cliente c = Fixtures.cliente("Juan Perez", false);
            c.setEmail("juan@mail.com");
            c.setDni(null);

            assertThat(PrivacidadArcoService.suprimirIdentificadores("Escribir a juan@mail.com (Juan).",
                    PrivacidadArcoService.identificadoresPersonales(c)))
                    .isEqualTo("Escribir a [dato suprimido] ([dato suprimido]).");
        }

        @Test
        void textoNuloDevuelveNulo() {
            assertThat(PrivacidadArcoService.suprimirIdentificadores(null, List.of("Juan"))).isNull();
        }
    }
}
