package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.auth.AuthResponse;
import com.milo.dto.negocio.ActualizarNegocioRequest;
import com.milo.dto.negocio.NegocioConfiguracionResponse;
import com.milo.dto.negocio.RegistroNegocioRequest;
import com.milo.dto.publico.NegocioPublicoResponse;
import com.milo.exception.ConsentimientoRequeridoException;
import com.milo.exception.EmailYaRegistradoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.NegocioRepository;
import com.milo.repository.ServicioRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class NegocioServiceTest {

    private static final Clock CLOCK = Fixtures.clockEn(LocalDate.of(2026, 12, 10), LocalTime.of(10, 30));
    private static final String CBU_VALIDO = "0000003100010000000001";
    private static final String PASSWORD = "Milo2026!";

    @Mock
    private NegocioRepository negocioRepository;
    @Mock
    private UsuarioNegocioRepository usuarioNegocioRepository;
    @Mock
    private ServicioRepository servicioRepository;
    @Mock
    private AuthService authService;
    @Mock
    private AuthContext authContext;

    /** BCrypt real (costo bajo) para verificar que la contraseña se guarda hasheada. */
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private NegocioService service;
    private Negocio negocioActual;

    @BeforeEach
    void setUp() {
        service = new NegocioService(negocioRepository, usuarioNegocioRepository, servicioRepository, authService,
                passwordEncoder, authContext, CLOCK);
        negocioActual = Fixtures.negocio(false);
        lenient().when(authContext.negocioIdActual()).thenReturn(negocioActual.getId());
    }

    // ------------------------------------------------------------------
    // Fixtures
    // ------------------------------------------------------------------

    private static RegistroNegocioRequest registro(Boolean consentimiento, String cbu, Boolean duracionAdmin,
            Integer cantidad) {
        return new RegistroNegocioRequest("  Estética Belgrano  ", " Estética ", "   ", " Av. Cabildo 1234 ",
                "", "Contacto@Estetica.com", cantidad, duracionAdmin, cbu, " ESTETICA.MP ",
                new RegistroNegocioRequest.AdminNegocio(" Laura Gómez ", "  Laura@Estetica.COM ", null, PASSWORD),
                consentimiento);
    }

    private static ActualizarNegocioRequest actualizar(boolean duracionAdmin, String cbu) {
        return new ActualizarNegocioRequest(" Nueva descripción ", " Av. Siempre Viva 742 ", "  ", null, 5, cbu,
                "", " TEST-mp-key ", duracionAdmin);
    }

    private void stubRegistroExitoso() {
        when(authService.emailRegistrado("laura@estetica.com")).thenReturn(false);
        when(negocioRepository.save(any(Negocio.class))).thenAnswer(inv -> {
            Negocio n = inv.getArgument(0);
            n.setId(UUID.randomUUID());
            return n;
        });
        when(usuarioNegocioRepository.saveAndFlush(any(UsuarioNegocio.class))).thenAnswer(inv -> {
            UsuarioNegocio u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
    }

    // ------------------------------------------------------------------
    // Registro público
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("registrarNegocio")
    class Registro {

        @ParameterizedTest
        @NullSource
        @ValueSource(booleans = false)
        void debeRechazarRegistroSinConsentimientoSinTocarRepositorios(Boolean consentimiento) {
            assertThatThrownBy(() -> service.registrarNegocio(registro(consentimiento, null, null, null)))
                    .isInstanceOf(ConsentimientoRequeridoException.class);

            verifyNoInteractions(negocioRepository, usuarioNegocioRepository, authService);
        }

        @Test
        void debeRegistrarNegocioHabilitadoConConsentimientoYFechaDelClock() {
            stubRegistroExitoso();

            service.registrarNegocio(registro(true, CBU_VALIDO, null, null));

            ArgumentCaptor<Negocio> captor = ArgumentCaptor.forClass(Negocio.class);
            verify(negocioRepository).save(captor.capture());
            Negocio n = captor.getValue();
            assertThat(n.isAceptoLey25326()).isTrue();
            assertThat(n.getFechaConsentimiento()).isEqualTo(OffsetDateTime.now(CLOCK));
            assertThat(n.getFechaConsentimiento().toInstant()).isEqualTo(Instant.now(CLOCK));
            assertThat(n.getEstado()).isEqualTo(EstadoNegocio.HABILITADO);
            assertThat(n.getMotivoSuspension()).isNull();
            assertThat(n.getNombre()).isEqualTo("Estética Belgrano");
            assertThat(n.getRubro()).isEqualTo("Estética");
            assertThat(n.getDireccionLocal()).isEqualTo("Av. Cabildo 1234");
            assertThat(n.getDescripcion()).isNull();
            assertThat(n.getTelefono()).isNull();
            assertThat(n.getEmail()).isEqualTo("contacto@estetica.com");
            assertThat(n.getCbu()).isEqualTo(CBU_VALIDO);
            assertThat(n.getCbuAlias()).isEqualTo("ESTETICA.MP");
        }

        @Test
        void debeAplicarValoresPorDefectoUnEmpleadoYDuracionFijaPorAdmin() {
            stubRegistroExitoso();

            service.registrarNegocio(registro(true, null, null, null));

            ArgumentCaptor<Negocio> captor = ArgumentCaptor.forClass(Negocio.class);
            verify(negocioRepository).save(captor.capture());
            assertThat(captor.getValue().getCantidadEmpleados()).isEqualTo(1);
            assertThat(captor.getValue().isDuracionDefinidaPorAdmin()).isTrue();
            assertThat(captor.getValue().getCbu()).isNull();
        }

        @Test
        void debeRespetarDuracionFlexibleYCantidadDeEmpleadosInformadas() {
            stubRegistroExitoso();

            service.registrarNegocio(registro(true, null, false, 7));

            ArgumentCaptor<Negocio> captor = ArgumentCaptor.forClass(Negocio.class);
            verify(negocioRepository).save(captor.capture());
            assertThat(captor.getValue().getCantidadEmpleados()).isEqualTo(7);
            assertThat(captor.getValue().isDuracionDefinidaPorAdmin()).isFalse();
        }

        @Test
        void debeCrearAdminActivoConEmailNormalizadoYPasswordBcryptYDevolverSuToken() {
            stubRegistroExitoso();
            AuthResponse token = new AuthResponse("jwt", AuthResponse.TIPO_BEARER, Instant.now(CLOCK), 7200, null);
            when(authService.emitirTokenUsuarioNegocio(any(UsuarioNegocio.class))).thenReturn(token);

            AuthResponse respuesta = service.registrarNegocio(registro(true, null, null, null));

            ArgumentCaptor<UsuarioNegocio> captor = ArgumentCaptor.forClass(UsuarioNegocio.class);
            verify(usuarioNegocioRepository).saveAndFlush(captor.capture());
            UsuarioNegocio admin = captor.getValue();
            assertThat(admin.getRol()).isEqualTo(RolSistema.ADMIN);
            assertThat(admin.isActivo()).isTrue();
            assertThat(admin.getEmail()).isEqualTo("laura@estetica.com");
            assertThat(admin.getNombreCompleto()).isEqualTo("Laura Gómez");
            assertThat(admin.getNegocio()).isNotNull();
            assertThat(admin.getNegocio().getId()).isNotNull();
            assertThat(admin.getPasswordHash()).isNotEqualTo(PASSWORD).startsWith("$2");
            assertThat(passwordEncoder.matches(PASSWORD, admin.getPasswordHash())).isTrue();
            verify(authService).emitirTokenUsuarioNegocio(admin);
            assertThat(respuesta).isSameAs(token);
        }

        @Test
        void debeRechazarEmailDeAdminYaRegistradoSinGuardarNada() {
            when(authService.emailRegistrado("laura@estetica.com")).thenReturn(true);

            assertThatThrownBy(() -> service.registrarNegocio(registro(true, null, null, null)))
                    .isInstanceOf(EmailYaRegistradoException.class);

            verifyNoInteractions(negocioRepository, usuarioNegocioRepository);
            verify(authService, never()).emitirTokenUsuarioNegocio(any());
        }

        @ParameterizedTest
        @ValueSource(strings = {"123", "00000031000100000000011", "0000-0031-0001-0000-00", "abcdefghijklmnopqrstuv"})
        void debeRechazarCbuInvalidoSinGuardarNada(String cbu) {
            when(authService.emailRegistrado("laura@estetica.com")).thenReturn(false);

            assertThatThrownBy(() -> service.registrarNegocio(registro(true, cbu, null, null)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(NegocioService.CODIGO_CBU_INVALIDO);

            verifyNoInteractions(negocioRepository, usuarioNegocioRepository);
        }

        @Test
        void debeTraducirViolacionDeUnicidadEnCarreraAEmailYaRegistrado() {
            when(authService.emailRegistrado("laura@estetica.com")).thenReturn(false);
            when(negocioRepository.save(any(Negocio.class))).thenAnswer(inv -> inv.getArgument(0));
            when(usuarioNegocioRepository.saveAndFlush(any(UsuarioNegocio.class)))
                    .thenThrow(new DataIntegrityViolationException("uk_usuarios_negocio_email_lower"));

            assertThatThrownBy(() -> service.registrarNegocio(registro(true, null, null, null)))
                    .isInstanceOf(EmailYaRegistradoException.class);
            verify(authService, never()).emitirTokenUsuarioNegocio(any());
        }
    }

    // ------------------------------------------------------------------
    // Configuración (ADMIN)
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("obtener / actualizar configuración")
    class Configuracion {

        @Test
        void debeObtenerLaConfiguracionDelNegocioDelToken() {
            when(negocioRepository.findById(negocioActual.getId())).thenReturn(Optional.of(negocioActual));

            NegocioConfiguracionResponse r = service.obtenerConfiguracion();

            assertThat(r.id()).isEqualTo(negocioActual.getId());
            assertThat(r.aceptoLey25326()).isTrue();
            verify(negocioRepository).findById(negocioActual.getId());
        }

        @Test
        void debeLanzarNoEncontradoSiElNegocioDelTokenNoExiste() {
            when(negocioRepository.findById(negocioActual.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.obtenerConfiguracion()).isInstanceOf(RecursoNoEncontradoException.class);
        }

        @Test
        void debeActualizarCamposEditablesYBorrarLosOpcionalesVacios() {
            negocioActual.setTelefono("1144445555");
            negocioActual.setCbuAlias("VIEJO.ALIAS");
            when(negocioRepository.findById(negocioActual.getId())).thenReturn(Optional.of(negocioActual));
            when(negocioRepository.save(any(Negocio.class))).thenAnswer(inv -> inv.getArgument(0));

            NegocioConfiguracionResponse r = service.actualizarConfiguracion(actualizar(false, CBU_VALIDO));

            ArgumentCaptor<Negocio> captor = ArgumentCaptor.forClass(Negocio.class);
            verify(negocioRepository).save(captor.capture());
            Negocio n = captor.getValue();
            assertThat(n.getDescripcion()).isEqualTo("Nueva descripción");
            assertThat(n.getDireccionLocal()).isEqualTo("Av. Siempre Viva 742");
            assertThat(n.getTelefono()).isNull();
            assertThat(n.getEmail()).isNull();
            assertThat(n.getCantidadEmpleados()).isEqualTo(5);
            assertThat(n.getCbu()).isEqualTo(CBU_VALIDO);
            assertThat(n.getCbuAlias()).isNull();
            assertThat(n.getMpPublicKey()).isEqualTo("TEST-mp-key");
            assertThat(r.duracionDefinidaPorAdmin()).isFalse();
            verify(servicioRepository, never())
                    .findByNegocioIdAndActivoTrueAndDuracionMinutosIsNullOrderByNombreAsc(any());
        }

        @Test
        void debeRechazarPasarADuracionFijaConServiciosActivosSinDuracionSinGuardar() {
            when(negocioRepository.findById(negocioActual.getId())).thenReturn(Optional.of(negocioActual));
            Servicio corte = Fixtures.servicio(negocioActual, "Corte", null);
            Servicio color = Fixtures.servicio(negocioActual, "Color", null);
            when(servicioRepository.findByNegocioIdAndActivoTrueAndDuracionMinutosIsNullOrderByNombreAsc(
                    negocioActual.getId())).thenReturn(List.of(color, corte));

            assertThatThrownBy(() -> service.actualizarConfiguracion(actualizar(true, null)))
                    .isInstanceOf(ReglaNegocioException.class)
                    .hasMessageContaining("Color, Corte")
                    .extracting("codigo").isEqualTo(NegocioService.CODIGO_SERVICIOS_SIN_DURACION);

            assertThat(negocioActual.isDuracionDefinidaPorAdmin()).isFalse();
            verify(negocioRepository, never()).save(any());
        }

        @Test
        void debePermitirPasarADuracionFijaSiTodosLosServiciosActivosTienenDuracion() {
            when(negocioRepository.findById(negocioActual.getId())).thenReturn(Optional.of(negocioActual));
            when(servicioRepository.findByNegocioIdAndActivoTrueAndDuracionMinutosIsNullOrderByNombreAsc(
                    negocioActual.getId())).thenReturn(List.of());
            when(negocioRepository.save(any(Negocio.class))).thenAnswer(inv -> inv.getArgument(0));

            assertThat(service.actualizarConfiguracion(actualizar(true, null)).duracionDefinidaPorAdmin()).isTrue();
        }

        @Test
        void noDebeRevalidarServiciosSiYaEstabaEnDuracionFija() {
            negocioActual.setDuracionDefinidaPorAdmin(true);
            when(negocioRepository.findById(negocioActual.getId())).thenReturn(Optional.of(negocioActual));
            when(negocioRepository.save(any(Negocio.class))).thenAnswer(inv -> inv.getArgument(0));

            service.actualizarConfiguracion(actualizar(true, null));

            verify(servicioRepository, never())
                    .findByNegocioIdAndActivoTrueAndDuracionMinutosIsNullOrderByNombreAsc(any());
        }

        @Test
        void debeRechazarCbuInvalidoAlActualizarSinGuardar() {
            when(negocioRepository.findById(negocioActual.getId())).thenReturn(Optional.of(negocioActual));

            assertThatThrownBy(() -> service.actualizarConfiguracion(actualizar(false, "12345")))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(NegocioService.CODIGO_CBU_INVALIDO);
            verify(negocioRepository, never()).save(any());
        }

        @Test
        void aislamientoMultiTenantSoloOperaSobreElNegocioDelTokenYSinEscriturasSiNoExiste() {
            when(negocioRepository.findById(negocioActual.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.actualizarConfiguracion(actualizar(false, null)))
                    .isInstanceOf(RecursoNoEncontradoException.class);

            verify(negocioRepository).findById(negocioActual.getId());
            verify(negocioRepository, never()).save(any());
        }
    }

    // ------------------------------------------------------------------
    // Portal público
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Portal público")
    class Publico {

        @Test
        void debeListarSoloNegociosHabilitados() {
            Negocio n = Fixtures.negocio(true);
            when(negocioRepository.findByEstadoOrderByNombreAsc(EstadoNegocio.HABILITADO)).thenReturn(List.of(n));

            List<NegocioPublicoResponse> r = service.listarNegociosPublicos();

            assertThat(r).singleElement().satisfies(p -> {
                assertThat(p.id()).isEqualTo(n.getId());
                assertThat(p.direccionLocal()).isEqualTo(n.getDireccionLocal());
            });
            verify(negocioRepository, never()).findAll();
        }

        @Test
        void debeOcultarNegocioDeshabilitadoComoNoEncontrado() {
            UUID id = UUID.randomUUID();
            when(negocioRepository.findByIdAndEstado(id, EstadoNegocio.HABILITADO)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.obtenerNegocioPublico(id))
                    .isInstanceOf(RecursoNoEncontradoException.class);
        }

        @Test
        void debeDevolverNegocioPublicoHabilitado() {
            Negocio n = Fixtures.negocio(true);
            when(negocioRepository.findByIdAndEstado(n.getId(), EstadoNegocio.HABILITADO)).thenReturn(Optional.of(n));

            assertThat(service.obtenerNegocioPublico(n.getId()).nombre()).isEqualTo(n.getNombre());
        }
    }

    @Nested
    @DisplayName("validarCbu")
    class ValidarCbu {

        @Test
        void aceptaCbuDe22DigitosYRecortaEspacios() {
            assertThat(NegocioService.validarCbu("  " + CBU_VALIDO + " ")).isEqualTo(CBU_VALIDO);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "   "})
        void cbuVacioSeGuardaComoNull(String cbu) {
            assertThat(NegocioService.validarCbu(cbu)).isNull();
        }
    }
}
