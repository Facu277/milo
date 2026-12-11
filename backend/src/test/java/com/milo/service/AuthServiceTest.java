package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.milo.config.JwtProperties;
import com.milo.config.security.JwtService;
import com.milo.config.security.LimitesDeIntentos;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Owner;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.auth.AuthResponse;
import com.milo.dto.auth.LoginRequest;
import com.milo.dto.auth.RegistroClienteRequest;
import com.milo.dto.auth.UsuarioResponse;
import com.milo.exception.ConsentimientoRequeridoException;
import com.milo.exception.CredencialesInvalidasException;
import com.milo.exception.CuentaInactivaException;
import com.milo.exception.DemasiadosIntentosException;
import com.milo.exception.EmailYaRegistradoException;
import com.milo.exception.NegocioDeshabilitadoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.TokenInvalidoException;
import com.milo.repository.ClienteRepository;
import com.milo.repository.OwnerRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final Instant AHORA = Instant.parse("2026-12-10T13:00:00Z");
    private static final Clock CLOCK = Clock.fixed(AHORA, ZONA);

    private static final String PASSWORD = "Milo2026!";
    private static final String HASH = "$2a$10$hashDePruebaQueNoEsLaContrasenaPlana000000000000000000";
    private static final String TOKEN = "jwt.de.prueba";
    private static final Instant EXPIRA_EN = AHORA.plusSeconds(7200);

    @Mock
    private OwnerRepository ownerRepository;
    @Mock
    private UsuarioNegocioRepository usuarioNegocioRepository;
    @Mock
    private ClienteRepository clienteRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private LimitesDeIntentos limitesDeIntentos;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(ownerRepository, usuarioNegocioRepository, clienteRepository,
                passwordEncoder, jwtService, limitesDeIntentos, CLOCK);
    }

    // ------------------------------------------------------------------
    // Fixtures
    // ------------------------------------------------------------------

    private static Owner owner() {
        Owner o = new Owner();
        o.setId(UUID.randomUUID());
        o.setNombre("Owner Milo");
        o.setEmail("owner@milo.com");
        o.setPasswordHash(HASH);
        return o;
    }

    private static Negocio negocio(EstadoNegocio estado) {
        Negocio n = new Negocio();
        n.setId(UUID.randomUUID());
        n.setNombre("Estética Belgrano");
        n.setEstado(estado);
        if (estado == EstadoNegocio.DESHABILITADO) {
            n.setMotivoSuspension("Falta de pago");
        }
        return n;
    }

    private static UsuarioNegocio usuarioNegocio(RolSistema rol, Negocio negocio, boolean activo) {
        UsuarioNegocio u = new UsuarioNegocio();
        u.setId(UUID.randomUUID());
        u.setNegocio(negocio);
        u.setNombreCompleto("Laura Gómez");
        u.setEmail("laura@estetica.com");
        u.setPasswordHash(HASH);
        u.setRol(rol);
        u.setActivo(activo);
        return u;
    }

    private static Cliente cliente() {
        Cliente c = new Cliente();
        c.setId(UUID.randomUUID());
        c.setNombreCompleto("Juan Pérez");
        c.setEmail("juan@mail.com");
        c.setTelefono("1155554444");
        c.setPasswordHash(HASH);
        c.setAceptoLey25326(true);
        c.setFechaConsentimiento(OffsetDateTime.now(CLOCK));
        return c;
    }

    private static RegistroClienteRequest registro(String email, String dni, Boolean consentimiento) {
        return new RegistroClienteRequest("  Juan Pérez  ", email, " 11 5555-4444 ", dni, PASSWORD, consentimiento);
    }

    private void stubEmisionToken() {
        when(jwtService.generarToken(any())).thenReturn(new JwtService.TokenEmitido(TOKEN, EXPIRA_EN));
        when(jwtService.getExpiracionSegundos()).thenReturn(7200L);
    }

    private UsuarioAutenticado principalEmitido() {
        ArgumentCaptor<UsuarioAutenticado> captor = ArgumentCaptor.forClass(UsuarioAutenticado.class);
        verify(jwtService).generarToken(captor.capture());
        return captor.getValue();
    }

    // ==================================================================
    // Login
    // ==================================================================

    @Nested
    @DisplayName("login")
    class Login {

        @Test
        void debeLoguearOwnerSinNegocioId() {
            Owner o = owner();
            when(ownerRepository.findByEmailNormalizado("owner@milo.com")).thenReturn(Optional.of(o));
            when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
            stubEmisionToken();

            AuthResponse resp = authService.login(new LoginRequest("owner@milo.com", PASSWORD));

            assertThat(resp.token()).isEqualTo(TOKEN);
            assertThat(resp.tipoToken()).isEqualTo("Bearer");
            assertThat(resp.expiraEn()).isEqualTo(EXPIRA_EN);
            assertThat(resp.expiraEnSegundos()).isEqualTo(7200L);
            assertThat(resp.usuario().rol()).isEqualTo(RolSistema.OWNER);
            assertThat(resp.usuario().id()).isEqualTo(o.getId());
            assertThat(resp.usuario().nombre()).isEqualTo("Owner Milo");
            assertThat(resp.usuario().negocioId()).isNull();
            assertThat(resp.usuario().negocioNombre()).isNull();

            UsuarioAutenticado emitido = principalEmitido();
            assertThat(emitido.rol()).isEqualTo(RolSistema.OWNER);
            assertThat(emitido.negocioId()).isNull();
            // Encontrado en owners: no se consultan las otras tablas.
            verifyNoInteractions(usuarioNegocioRepository, clienteRepository);
        }

        @ParameterizedTest
        @EnumSource(value = RolSistema.class, names = {"ADMIN", "EMPLEADO"})
        void debeLoguearUsuarioDeNegocioConNegocioIdYNombreDelNegocio(RolSistema rol) {
            Negocio n = negocio(EstadoNegocio.HABILITADO);
            UsuarioNegocio u = usuarioNegocio(rol, n, true);
            when(usuarioNegocioRepository.findByEmailNormalizado("laura@estetica.com")).thenReturn(Optional.of(u));
            when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
            stubEmisionToken();

            AuthResponse resp = authService.login(new LoginRequest("laura@estetica.com", PASSWORD));

            assertThat(resp.usuario().rol()).isEqualTo(rol);
            assertThat(resp.usuario().negocioId()).isEqualTo(n.getId());
            assertThat(resp.usuario().negocioNombre()).isEqualTo("Estética Belgrano");
            UsuarioAutenticado emitido = principalEmitido();
            assertThat(emitido.rol()).isEqualTo(rol);
            assertThat(emitido.negocioId()).isEqualTo(n.getId());
            assertThat(emitido.id()).isEqualTo(u.getId());
            verifyNoInteractions(clienteRepository);
        }

        @Test
        void debeLoguearClienteNoAnonimizadoSinNegocioId() {
            Cliente c = cliente();
            when(clienteRepository.findByEmailNormalizadoAndAnonimizadoFalse("juan@mail.com"))
                    .thenReturn(Optional.of(c));
            when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
            stubEmisionToken();

            AuthResponse resp = authService.login(new LoginRequest("juan@mail.com", PASSWORD));

            assertThat(resp.usuario().rol()).isEqualTo(RolSistema.CLIENTE);
            assertThat(resp.usuario().id()).isEqualTo(c.getId());
            assertThat(resp.usuario().negocioId()).isNull();
            assertThat(principalEmitido().negocioId()).isNull();
            verify(ownerRepository).findByEmailNormalizado("juan@mail.com");
            verify(usuarioNegocioRepository).findByEmailNormalizado("juan@mail.com");
        }

        @Test
        void debeNormalizarEmailConMayusculasYEspaciosAntesDeBuscar() {
            Owner o = owner();
            when(ownerRepository.findByEmailNormalizado("owner@milo.com")).thenReturn(Optional.of(o));
            when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
            stubEmisionToken();

            authService.login(new LoginRequest("   OWNER@Milo.COM  ", PASSWORD));

            verify(ownerRepository).findByEmailNormalizado("owner@milo.com");
        }

        @Test
        void debeRechazarContrasenaIncorrectaConMensajeGenerico() {
            when(ownerRepository.findByEmailNormalizado("owner@milo.com")).thenReturn(Optional.of(owner()));
            when(passwordEncoder.matches("incorrecta", HASH)).thenReturn(false);

            assertThatThrownBy(() -> authService.login(new LoginRequest("owner@milo.com", "incorrecta")))
                    .isInstanceOf(CredencialesInvalidasException.class)
                    .hasMessage(CredencialesInvalidasException.MENSAJE);

            verify(jwtService, never()).generarToken(any());
            verifyNoInteractions(usuarioNegocioRepository, clienteRepository);
        }

        @Test
        void debeRechazarEmailInexistenteConMismoMensajeYEjecutarIgualComparacionBcrypt() {
            when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$hashFicticio");

            assertThatThrownBy(() -> authService.login(new LoginRequest("nadie@milo.com", PASSWORD)))
                    .isInstanceOf(CredencialesInvalidasException.class)
                    .hasMessage(CredencialesInvalidasException.MENSAJE)
                    .extracting(ex -> ((CredencialesInvalidasException) ex).getCodigo())
                    .isEqualTo(CredencialesInvalidasException.CODIGO);

            // Mitigación de enumeración por tiempo: se compara contra un hash ficticio.
            verify(passwordEncoder).matches(PASSWORD, "$2a$10$hashFicticio");
            verify(clienteRepository).findByEmailNormalizadoAndAnonimizadoFalse("nadie@milo.com");
            verify(jwtService, never()).generarToken(any());
        }

        @Test
        void debeReutilizarElHashFicticioEntreIntentosConEmailInexistente() {
            when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$hashFicticio");
            LoginRequest req = new LoginRequest("nadie@milo.com", PASSWORD);

            assertThatThrownBy(() -> authService.login(req)).isInstanceOf(CredencialesInvalidasException.class);
            assertThatThrownBy(() -> authService.login(req)).isInstanceOf(CredencialesInvalidasException.class);

            verify(passwordEncoder, times(1)).encode(anyString());
            verify(passwordEncoder, times(2)).matches(PASSWORD, "$2a$10$hashFicticio");
        }

        @Test
        void debeRechazarPasswordNulaSinLlamarAlEncoder() {
            when(ownerRepository.findByEmailNormalizado("owner@milo.com")).thenReturn(Optional.of(owner()));

            assertThatThrownBy(() -> authService.login(new LoginRequest("owner@milo.com", null)))
                    .isInstanceOf(CredencialesInvalidasException.class);

            verify(passwordEncoder, never()).matches(any(), any());
        }

        @Test
        void debeRechazarCuentaSinHashAlmacenado() {
            Owner o = owner();
            o.setPasswordHash(null);
            when(ownerRepository.findByEmailNormalizado("owner@milo.com")).thenReturn(Optional.of(o));

            assertThatThrownBy(() -> authService.login(new LoginRequest("owner@milo.com", PASSWORD)))
                    .isInstanceOf(CredencialesInvalidasException.class);
        }

        @Test
        void debeLanzarNegocioDeshabilitadoSoloSiLaContrasenaEsCorrecta() {
            UsuarioNegocio u = usuarioNegocio(RolSistema.ADMIN, negocio(EstadoNegocio.DESHABILITADO), true);
            when(usuarioNegocioRepository.findByEmailNormalizado("laura@estetica.com")).thenReturn(Optional.of(u));
            when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);

            assertThatThrownBy(() -> authService.login(new LoginRequest("laura@estetica.com", PASSWORD)))
                    .isInstanceOf(NegocioDeshabilitadoException.class)
                    .hasMessageContaining("Estética Belgrano");

            verify(jwtService, never()).generarToken(any());
        }

        @Test
        void noDebeRevelarNegocioDeshabilitadoConContrasenaIncorrecta() {
            UsuarioNegocio u = usuarioNegocio(RolSistema.ADMIN, negocio(EstadoNegocio.DESHABILITADO), true);
            when(usuarioNegocioRepository.findByEmailNormalizado("laura@estetica.com")).thenReturn(Optional.of(u));
            when(passwordEncoder.matches("incorrecta", HASH)).thenReturn(false);

            assertThatThrownBy(() -> authService.login(new LoginRequest("laura@estetica.com", "incorrecta")))
                    .isInstanceOf(CredencialesInvalidasException.class)
                    .hasMessage(CredencialesInvalidasException.MENSAJE);
        }

        @Test
        void debeRechazarCuentaInactivaConContrasenaCorrecta() {
            UsuarioNegocio u = usuarioNegocio(RolSistema.EMPLEADO, negocio(EstadoNegocio.HABILITADO), false);
            when(usuarioNegocioRepository.findByEmailNormalizado("laura@estetica.com")).thenReturn(Optional.of(u));
            when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);

            assertThatThrownBy(() -> authService.login(new LoginRequest("laura@estetica.com", PASSWORD)))
                    .isInstanceOf(CuentaInactivaException.class);

            verify(jwtService, never()).generarToken(any());
        }

        @Test
        void noDebeRevelarCuentaInactivaConContrasenaIncorrecta() {
            UsuarioNegocio u = usuarioNegocio(RolSistema.EMPLEADO, negocio(EstadoNegocio.HABILITADO), false);
            when(usuarioNegocioRepository.findByEmailNormalizado("laura@estetica.com")).thenReturn(Optional.of(u));
            when(passwordEncoder.matches("incorrecta", HASH)).thenReturn(false);

            assertThatThrownBy(() -> authService.login(new LoginRequest("laura@estetica.com", "incorrecta")))
                    .isInstanceOf(CredencialesInvalidasException.class);
        }

        @Test
        void negocioDeshabilitadoTienePrioridadSobreCuentaInactiva() {
            UsuarioNegocio u = usuarioNegocio(RolSistema.EMPLEADO, negocio(EstadoNegocio.DESHABILITADO), false);
            when(usuarioNegocioRepository.findByEmailNormalizado("laura@estetica.com")).thenReturn(Optional.of(u));
            when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);

            assertThatThrownBy(() -> authService.login(new LoginRequest("laura@estetica.com", PASSWORD)))
                    .isInstanceOf(NegocioDeshabilitadoException.class);
        }

        @Test
        void clienteAnonimizadoNoPuedeLoguearse() {
            // La consulta del login excluye anonimizados: para el servicio la cuenta "no existe".
            when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$hashFicticio");

            assertThatThrownBy(() -> authService.login(new LoginRequest("anon_123@milo.local", PASSWORD)))
                    .isInstanceOf(CredencialesInvalidasException.class)
                    .hasMessage(CredencialesInvalidasException.MENSAJE);

            verify(clienteRepository).findByEmailNormalizadoAndAnonimizadoFalse("anon_123@milo.local");
            verify(jwtService, never()).generarToken(any());
        }

        @Test
        void debeRechazarClienteConContrasenaIncorrecta() {
            when(clienteRepository.findByEmailNormalizadoAndAnonimizadoFalse("juan@mail.com"))
                    .thenReturn(Optional.of(cliente()));
            when(passwordEncoder.matches("incorrecta", HASH)).thenReturn(false);

            assertThatThrownBy(() -> authService.login(new LoginRequest("juan@mail.com", "incorrecta")))
                    .isInstanceOf(CredencialesInvalidasException.class);
            verify(jwtService, never()).generarToken(any());
        }

        // ---- límite de logins fallidos por email (N4) ----

        @Test
        void unLoginFallidoSeCuentaPorElEmailNormalizado() {
            when(ownerRepository.findByEmailNormalizado("owner@milo.com")).thenReturn(Optional.of(owner()));
            when(passwordEncoder.matches("incorrecta", HASH)).thenReturn(false);

            assertThatThrownBy(() -> authService.login(new LoginRequest(" Owner@Milo.com ", "incorrecta")))
                    .isInstanceOf(CredencialesInvalidasException.class);

            verify(limitesDeIntentos).verificarLoginPorEmail("owner@milo.com");
            verify(limitesDeIntentos).registrarLoginFallido("owner@milo.com");
            verify(limitesDeIntentos, never()).registrarLoginExitoso(any());
        }

        @Test
        void unLoginConEmailInexistenteTambienSeCuentaParaNoRevelarQueNoExiste() {
            when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$hashFicticio");

            assertThatThrownBy(() -> authService.login(new LoginRequest("nadie@milo.com", PASSWORD)))
                    .isInstanceOf(CredencialesInvalidasException.class);

            verify(limitesDeIntentos).registrarLoginFallido("nadie@milo.com");
        }

        @Test
        void unLoginExitosoReiniciaElContadorDelEmail() {
            when(ownerRepository.findByEmailNormalizado("owner@milo.com")).thenReturn(Optional.of(owner()));
            when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
            stubEmisionToken();

            authService.login(new LoginRequest("owner@milo.com", PASSWORD));

            verify(limitesDeIntentos).registrarLoginExitoso("owner@milo.com");
            verify(limitesDeIntentos, never()).registrarLoginFallido(any());
        }

        @Test
        void conElEmailBloqueadoResponde429SinConsultarCuentasNiContrasena() {
            org.mockito.Mockito.doThrow(new DemasiadosIntentosException(42))
                    .when(limitesDeIntentos).verificarLoginPorEmail("owner@milo.com");

            assertThatThrownBy(() -> authService.login(new LoginRequest("owner@milo.com", PASSWORD)))
                    .isInstanceOf(DemasiadosIntentosException.class)
                    .satisfies(e -> assertThat(((DemasiadosIntentosException) e).getReintentarEnSegundos())
                            .isEqualTo(42));

            verifyNoInteractions(ownerRepository, usuarioNegocioRepository, clienteRepository, passwordEncoder,
                    jwtService);
            verify(limitesDeIntentos, never()).registrarLoginFallido(any());
        }

        @Test
        void negocioDeshabilitadoConContrasenaCorrectaNoCuentaComoFallo() {
            UsuarioNegocio u = usuarioNegocio(RolSistema.ADMIN, negocio(EstadoNegocio.DESHABILITADO), true);
            when(usuarioNegocioRepository.findByEmailNormalizado("laura@estetica.com")).thenReturn(Optional.of(u));
            when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);

            assertThatThrownBy(() -> authService.login(new LoginRequest("laura@estetica.com", PASSWORD)))
                    .isInstanceOf(NegocioDeshabilitadoException.class);

            verify(limitesDeIntentos, never()).registrarLoginFallido(any());
        }
    }

    // ==================================================================
    // Registro de cliente
    // ==================================================================

    @Nested
    @DisplayName("registrarCliente")
    class RegistrarCliente {

        @Test
        void debeRechazarRegistroSinConsentimientoSinGuardarNada() {
            assertThatThrownBy(() -> authService.registrarCliente(registro("juan@mail.com", null, false)))
                    .isInstanceOf(ConsentimientoRequeridoException.class)
                    .hasMessage(ConsentimientoRequeridoException.MENSAJE);

            verify(clienteRepository, never()).saveAndFlush(any());
            verify(clienteRepository, never()).save(any());
            verify(passwordEncoder, never()).encode(any());
            verifyNoInteractions(jwtService);
        }

        @Test
        void debeRechazarRegistroConConsentimientoNulo() {
            assertThatThrownBy(() -> authService.registrarCliente(registro("juan@mail.com", null, null)))
                    .isInstanceOf(ConsentimientoRequeridoException.class);

            verifyNoInteractions(clienteRepository, ownerRepository, usuarioNegocioRepository, jwtService);
        }

        @Test
        void debeRechazarEmailYaRegistradoComoOwner() {
            when(ownerRepository.existsByEmailNormalizado("juan@mail.com")).thenReturn(true);

            assertThatThrownBy(() -> authService.registrarCliente(registro("juan@mail.com", null, true)))
                    .isInstanceOf(EmailYaRegistradoException.class);

            verify(clienteRepository, never()).saveAndFlush(any());
        }

        @Test
        void debeRechazarEmailYaRegistradoComoUsuarioDeNegocio() {
            when(usuarioNegocioRepository.existsByEmailNormalizado("juan@mail.com")).thenReturn(true);

            assertThatThrownBy(() -> authService.registrarCliente(registro("juan@mail.com", null, true)))
                    .isInstanceOf(EmailYaRegistradoException.class);

            verify(clienteRepository, never()).saveAndFlush(any());
        }

        @Test
        void debeRechazarEmailYaRegistradoComoCliente() {
            when(clienteRepository.existsByEmailNormalizado("juan@mail.com")).thenReturn(true);

            assertThatThrownBy(() -> authService.registrarCliente(registro("juan@mail.com", null, true)))
                    .isInstanceOf(EmailYaRegistradoException.class);

            verify(clienteRepository, never()).saveAndFlush(any());
            verify(passwordEncoder, never()).encode(any());
        }

        @Test
        void debeChequearEmailRepetidoUsandoElEmailNormalizado() {
            when(ownerRepository.existsByEmailNormalizado("juan@mail.com")).thenReturn(true);

            assertThatThrownBy(() -> authService.registrarCliente(registro("  JUAN@Mail.com ", null, true)))
                    .isInstanceOf(EmailYaRegistradoException.class);

            verify(ownerRepository).existsByEmailNormalizado("juan@mail.com");
        }

        @Test
        void debeTraducirCarreraDeIntegridadAEmailYaRegistrado() {
            when(passwordEncoder.encode(PASSWORD)).thenReturn(HASH);
            when(clienteRepository.saveAndFlush(any(Cliente.class)))
                    .thenThrow(new DataIntegrityViolationException("uk_clientes_email"));

            assertThatThrownBy(() -> authService.registrarCliente(registro("juan@mail.com", null, true)))
                    .isInstanceOf(EmailYaRegistradoException.class);

            verifyNoInteractions(jwtService);
        }

        @Test
        void debeGuardarClienteConHashFechaDelClockYDatosNormalizados() {
            when(passwordEncoder.encode(PASSWORD)).thenReturn(HASH);
            UUID idGenerado = UUID.randomUUID();
            when(clienteRepository.saveAndFlush(any(Cliente.class))).thenAnswer(inv -> {
                Cliente c = inv.getArgument(0);
                c.setId(idGenerado);
                return c;
            });
            stubEmisionToken();

            AuthResponse resp = authService.registrarCliente(registro("  Juan@Mail.COM ", " 30111222 ", true));

            ArgumentCaptor<Cliente> captor = ArgumentCaptor.forClass(Cliente.class);
            verify(clienteRepository).saveAndFlush(captor.capture());
            Cliente guardado = captor.getValue();
            assertThat(guardado.getEmail()).isEqualTo("juan@mail.com");
            assertThat(guardado.getNombreCompleto()).isEqualTo("Juan Pérez");
            assertThat(guardado.getTelefono()).isEqualTo("11 5555-4444");
            assertThat(guardado.getDni()).isEqualTo("30111222");
            assertThat(guardado.getPasswordHash()).isEqualTo(HASH).isNotEqualTo(PASSWORD);
            assertThat(guardado.isAceptoLey25326()).isTrue();
            assertThat(guardado.getFechaConsentimiento()).isEqualTo(OffsetDateTime.now(CLOCK));
            assertThat(guardado.getFechaConsentimiento().toInstant()).isEqualTo(AHORA);
            assertThat(guardado.isAnonimizado()).isFalse();

            assertThat(resp.token()).isEqualTo(TOKEN);
            assertThat(resp.usuario().id()).isEqualTo(idGenerado);
            assertThat(resp.usuario().rol()).isEqualTo(RolSistema.CLIENTE);
            assertThat(resp.usuario().negocioId()).isNull();
            UsuarioAutenticado emitido = principalEmitido();
            assertThat(emitido.rol()).isEqualTo(RolSistema.CLIENTE);
            assertThat(emitido.email()).isEqualTo("juan@mail.com");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   "})
        void debeGuardarDniNuloCuandoVieneVacio(String dni) {
            when(passwordEncoder.encode(PASSWORD)).thenReturn(HASH);
            when(clienteRepository.saveAndFlush(any(Cliente.class))).thenAnswer(inv -> {
                Cliente c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });
            stubEmisionToken();

            authService.registrarCliente(registro("juan@mail.com", dni, true));

            ArgumentCaptor<Cliente> captor = ArgumentCaptor.forClass(Cliente.class);
            verify(clienteRepository).saveAndFlush(captor.capture());
            assertThat(captor.getValue().getDni()).isNull();
        }

        @Test
        void debeGuardarHashBcryptRealQueVerificaLaContrasenaYNoEsTextoPlano() {
            PasswordEncoder bcrypt = new BCryptPasswordEncoder(4);
            AuthService conBcrypt = new AuthService(ownerRepository, usuarioNegocioRepository, clienteRepository,
                    bcrypt, jwtService, limitesDeIntentos, CLOCK);
            when(clienteRepository.saveAndFlush(any(Cliente.class))).thenAnswer(inv -> {
                Cliente c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });
            stubEmisionToken();

            conBcrypt.registrarCliente(registro("juan@mail.com", null, true));

            ArgumentCaptor<Cliente> captor = ArgumentCaptor.forClass(Cliente.class);
            verify(clienteRepository).saveAndFlush(captor.capture());
            String hash = captor.getValue().getPasswordHash();
            assertThat(hash).doesNotContain(PASSWORD).startsWith("$2");
            assertThat(bcrypt.matches(PASSWORD, hash)).isTrue();
        }
    }

    // ==================================================================
    // Perfil
    // ==================================================================

    @Nested
    @DisplayName("obtenerPerfil")
    class ObtenerPerfil {

        @Test
        void debeDevolverPerfilDeOwner() {
            Owner o = owner();
            when(ownerRepository.findById(o.getId())).thenReturn(Optional.of(o));

            UsuarioResponse perfil = authService.obtenerPerfil(
                    new UsuarioAutenticado(o.getId(), o.getEmail(), RolSistema.OWNER, null));

            assertThat(perfil.rol()).isEqualTo(RolSistema.OWNER);
            assertThat(perfil.nombre()).isEqualTo("Owner Milo");
            assertThat(perfil.negocioId()).isNull();
        }

        @Test
        void debeDevolverPerfilDeAdminDentroDeSuNegocio() {
            Negocio n = negocio(EstadoNegocio.HABILITADO);
            UsuarioNegocio u = usuarioNegocio(RolSistema.ADMIN, n, true);
            when(usuarioNegocioRepository.findConNegocioByIdAndNegocioId(u.getId(), n.getId()))
                    .thenReturn(Optional.of(u));

            UsuarioResponse perfil = authService.obtenerPerfil(
                    new UsuarioAutenticado(u.getId(), u.getEmail(), RolSistema.ADMIN, n.getId()));

            assertThat(perfil.negocioId()).isEqualTo(n.getId());
            assertThat(perfil.negocioNombre()).isEqualTo("Estética Belgrano");
            assertThat(perfil.rol()).isEqualTo(RolSistema.ADMIN);
        }

        @Test
        void debeDevolverPerfilDeCliente() {
            Cliente c = cliente();
            when(clienteRepository.findByIdAndAnonimizadoFalse(c.getId())).thenReturn(Optional.of(c));

            UsuarioResponse perfil = authService.obtenerPerfil(
                    new UsuarioAutenticado(c.getId(), c.getEmail(), RolSistema.CLIENTE, null));

            assertThat(perfil.rol()).isEqualTo(RolSistema.CLIENTE);
            assertThat(perfil.nombre()).isEqualTo("Juan Pérez");
        }

        @Test
        void debeLanzarNoEncontradoSiAdminConsultaConNegocioIdAjeno() {
            UUID usuarioId = UUID.randomUUID();
            UUID otroNegocio = UUID.randomUUID();
            when(usuarioNegocioRepository.findConNegocioByIdAndNegocioId(usuarioId, otroNegocio))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.obtenerPerfil(
                    new UsuarioAutenticado(usuarioId, "x@y.com", RolSistema.ADMIN, otroNegocio)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
        }

        @Test
        void debeLanzarNoEncontradoSiOwnerNoExiste() {
            UUID id = UUID.randomUUID();
            assertThatThrownBy(() -> authService.obtenerPerfil(
                    new UsuarioAutenticado(id, "x@y.com", RolSistema.OWNER, null)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
        }

        @Test
        void debeLanzarNoEncontradoSiClienteFueAnonimizado() {
            UUID id = UUID.randomUUID();
            assertThatThrownBy(() -> authService.obtenerPerfil(
                    new UsuarioAutenticado(id, "x@y.com", RolSistema.CLIENTE, null)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(clienteRepository).findByIdAndAnonimizadoFalse(id);
        }
    }

    // ==================================================================
    // Vigencia de sesión
    // ==================================================================

    @Nested
    @DisplayName("verificarSesionVigente")
    class VerificarSesionVigente {

        @Test
        void ownerExistenteTieneSesionVigente() {
            UUID id = UUID.randomUUID();
            when(ownerRepository.existsById(id)).thenReturn(true);

            assertThatCode(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(id, "owner@milo.com", RolSistema.OWNER, null)))
                    .doesNotThrowAnyException();
        }

        @Test
        void ownerEliminadoInvalidaLaSesion() {
            UUID id = UUID.randomUUID();
            when(ownerRepository.existsById(id)).thenReturn(false);

            assertThatThrownBy(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(id, "owner@milo.com", RolSistema.OWNER, null)))
                    .isInstanceOf(TokenInvalidoException.class);
        }

        @ParameterizedTest
        @EnumSource(value = RolSistema.class, names = {"ADMIN", "EMPLEADO"})
        void usuarioDeNegocioActivoEnNegocioHabilitadoTieneSesionVigente(RolSistema rol) {
            Negocio n = negocio(EstadoNegocio.HABILITADO);
            UsuarioNegocio u = usuarioNegocio(rol, n, true);
            when(usuarioNegocioRepository.findConNegocioByIdAndNegocioId(u.getId(), n.getId()))
                    .thenReturn(Optional.of(u));

            assertThatCode(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(u.getId(), u.getEmail(), rol, n.getId())))
                    .doesNotThrowAnyException();
        }

        @Test
        void tokenConNegocioIdAjenoNoEsVigente() {
            UUID usuarioId = UUID.randomUUID();
            UUID otroNegocio = UUID.randomUUID();
            when(usuarioNegocioRepository.findConNegocioByIdAndNegocioId(usuarioId, otroNegocio))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(usuarioId, "x@y.com", RolSistema.ADMIN, otroNegocio)))
                    .isInstanceOf(TokenInvalidoException.class);
        }

        @Test
        void cambioDeRolInvalidaLaSesion() {
            Negocio n = negocio(EstadoNegocio.HABILITADO);
            UsuarioNegocio u = usuarioNegocio(RolSistema.EMPLEADO, n, true);
            when(usuarioNegocioRepository.findConNegocioByIdAndNegocioId(u.getId(), n.getId()))
                    .thenReturn(Optional.of(u));

            // Token emitido cuando era ADMIN; hoy es EMPLEADO.
            assertThatThrownBy(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(u.getId(), u.getEmail(), RolSistema.ADMIN, n.getId())))
                    .isInstanceOf(TokenInvalidoException.class);
        }

        @Test
        void negocioDeshabilitadoInvalidaLaSesionDelAdmin() {
            Negocio n = negocio(EstadoNegocio.DESHABILITADO);
            UsuarioNegocio u = usuarioNegocio(RolSistema.ADMIN, n, true);
            when(usuarioNegocioRepository.findConNegocioByIdAndNegocioId(u.getId(), n.getId()))
                    .thenReturn(Optional.of(u));

            assertThatThrownBy(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(u.getId(), u.getEmail(), RolSistema.ADMIN, n.getId())))
                    .isInstanceOf(NegocioDeshabilitadoException.class);
        }

        @Test
        void cuentaDadaDeBajaInvalidaLaSesion() {
            Negocio n = negocio(EstadoNegocio.HABILITADO);
            UsuarioNegocio u = usuarioNegocio(RolSistema.EMPLEADO, n, false);
            when(usuarioNegocioRepository.findConNegocioByIdAndNegocioId(u.getId(), n.getId()))
                    .thenReturn(Optional.of(u));

            assertThatThrownBy(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(u.getId(), u.getEmail(), RolSistema.EMPLEADO, n.getId())))
                    .isInstanceOf(CuentaInactivaException.class);
        }

        @Test
        void clienteVigenteTieneSesion() {
            UUID id = UUID.randomUUID();
            when(clienteRepository.existsVigenteByIdAndEmail(id, "juan@mail.com")).thenReturn(true);

            assertThatCode(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(id, "juan@mail.com", RolSistema.CLIENTE, null)))
                    .doesNotThrowAnyException();
        }

        @Test
        void clienteAnonimizadoInvalidaLaSesion() {
            UUID id = UUID.randomUUID();
            // Anonimizado o con el email cambiado por rectificación ARCO.
            when(clienteRepository.existsVigenteByIdAndEmail(id, "juan@mail.com")).thenReturn(false);

            assertThatThrownBy(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(id, "juan@mail.com", RolSistema.CLIENTE, null)))
                    .isInstanceOf(TokenInvalidoException.class);
        }

        @Test
        void clienteConEmailDelTokenDistintoAlActualNoTieneSesionVigente() {
            // Simula la BD: el cliente rectificó su email a "juan.nuevo@mail.com".
            UUID id = UUID.randomUUID();
            when(clienteRepository.existsVigenteByIdAndEmail(eq(id), any()))
                    .thenAnswer(inv -> "juan.nuevo@mail.com".equals(inv.getArgument(1)));

            assertThatThrownBy(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(id, "juan@mail.com", RolSistema.CLIENTE, null)))
                    .isInstanceOf(TokenInvalidoException.class)
                    .extracting(e -> ((TokenInvalidoException) e).getStatus().value()).isEqualTo(401);
            assertThatCode(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(id, "juan.nuevo@mail.com", RolSistema.CLIENTE, null)))
                    .doesNotThrowAnyException();
        }

        @Test
        void elEmailDelTokenDelClienteSeNormalizaAntesDeCompararlo() {
            UUID id = UUID.randomUUID();
            when(clienteRepository.existsVigenteByIdAndEmail(id, "juan@mail.com")).thenReturn(true);

            assertThatCode(() -> authService.verificarSesionVigente(
                    new UsuarioAutenticado(id, " Juan@MAIL.com ", RolSistema.CLIENTE, null)))
                    .doesNotThrowAnyException();
            verify(clienteRepository, never()).existsByIdAndAnonimizadoFalse(any());
        }

        @Test
        void tokenDeClienteEmitidoAntesDeRectificarElEmailQuedaRechazado() {
            JwtService jwtReal = new JwtService(
                    new JwtProperties("clave-de-prueba-de-al-menos-32-bytes-para-hs256", 120, "milo"), CLOCK);
            AuthService service = new AuthService(ownerRepository, usuarioNegocioRepository, clienteRepository,
                    passwordEncoder, jwtReal, limitesDeIntentos, CLOCK);
            Cliente c = cliente();
            String tokenViejo = service.emitirTokenCliente(c).token();
            c.setEmail("juan.nuevo@mail.com");
            String tokenNuevo = service.emitirTokenCliente(c).token();
            when(clienteRepository.existsVigenteByIdAndEmail(eq(c.getId()), any()))
                    .thenAnswer(inv -> c.getEmail().equals(inv.getArgument(1)));

            assertThatThrownBy(() -> service.verificarSesionVigente(jwtReal.validarToken(tokenViejo)))
                    .isInstanceOf(TokenInvalidoException.class);
            assertThatCode(() -> service.verificarSesionVigente(jwtReal.validarToken(tokenNuevo)))
                    .doesNotThrowAnyException();
        }

        @Test
        void tokenEmitidoAntesDeDeshabilitarElNegocioQuedaRechazado() {
            // JwtService real: el token sigue siendo criptográficamente válido después de deshabilitar.
            JwtService jwtReal = new JwtService(
                    new JwtProperties("clave-de-prueba-de-al-menos-32-bytes-para-hs256", 120, "milo"), CLOCK);
            AuthService service = new AuthService(ownerRepository, usuarioNegocioRepository, clienteRepository,
                    passwordEncoder, jwtReal, limitesDeIntentos, CLOCK);
            Negocio n = negocio(EstadoNegocio.HABILITADO);
            UsuarioNegocio u = usuarioNegocio(RolSistema.ADMIN, n, true);
            when(usuarioNegocioRepository.findByEmailNormalizado("laura@estetica.com")).thenReturn(Optional.of(u));
            when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
            when(usuarioNegocioRepository.findConNegocioByIdAndNegocioId(u.getId(), n.getId()))
                    .thenReturn(Optional.of(u));

            String token = service.login(new LoginRequest("laura@estetica.com", PASSWORD)).token();
            UsuarioAutenticado principal = jwtReal.validarToken(token);
            assertThatCode(() -> service.verificarSesionVigente(principal)).doesNotThrowAnyException();

            // El Owner deshabilita el negocio con el token todavía vigente.
            n.setEstado(EstadoNegocio.DESHABILITADO);
            n.setMotivoSuspension("Incumplimiento de términos");

            UsuarioAutenticado mismoPrincipal = jwtReal.validarToken(token);
            assertThatThrownBy(() -> service.verificarSesionVigente(mismoPrincipal))
                    .isInstanceOf(NegocioDeshabilitadoException.class);
            verify(usuarioNegocioRepository, times(2)).findConNegocioByIdAndNegocioId(eq(u.getId()), eq(n.getId()));
        }
    }
}
