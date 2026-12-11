package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.EmpleadoServicio;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.empleado.EmpleadoActualizarRequest;
import com.milo.dto.empleado.EmpleadoCrearRequest;
import com.milo.dto.empleado.EmpleadoResponse;
import com.milo.dto.empleado.ServicioAsignadoResponse;
import com.milo.dto.publico.PrestadorPublicoResponse;
import com.milo.exception.EmailYaRegistradoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.AgendaEmpleadoRepository;
import com.milo.repository.EmpleadoServicioRepository;
import com.milo.repository.NegocioRepository;
import com.milo.repository.ServicioRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class EmpleadoServiceTest {

    private static final String PASSWORD = "Empleado2026!";

    @Mock
    private UsuarioNegocioRepository usuarioNegocioRepository;
    @Mock
    private ServicioRepository servicioRepository;
    @Mock
    private EmpleadoServicioRepository empleadoServicioRepository;
    @Mock
    private AgendaEmpleadoRepository agendaEmpleadoRepository;
    @Mock
    private NegocioRepository negocioRepository;
    @Mock
    private ServicioService servicioService;
    @Mock
    private AuthService authService;
    @Mock
    private AuthContext authContext;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private EmpleadoService service;
    private Negocio negocio;
    private UsuarioNegocio adminActual;
    private UsuarioNegocio empleado;

    @BeforeEach
    void setUp() {
        service = new EmpleadoService(usuarioNegocioRepository, servicioRepository, empleadoServicioRepository,
                agendaEmpleadoRepository, negocioRepository, servicioService, authService, passwordEncoder,
                authContext);
        negocio = Fixtures.negocio(true);
        adminActual = Fixtures.usuario(negocio, "Laura Gomez", RolSistema.ADMIN);
        empleado = Fixtures.usuario(negocio, "Martin Diaz", RolSistema.EMPLEADO);
        lenient().when(authContext.negocioIdActual()).thenReturn(negocio.getId());
        lenient().when(authContext.usuarioActual()).thenReturn(Fixtures.autenticado(adminActual));
        lenient().when(usuarioNegocioRepository.findByIdAndNegocioId(adminActual.getId(), negocio.getId()))
                .thenReturn(Optional.of(adminActual));
        lenient().when(usuarioNegocioRepository.findByIdAndNegocioId(empleado.getId(), negocio.getId()))
                .thenReturn(Optional.of(empleado));
        lenient().when(usuarioNegocioRepository.save(any(UsuarioNegocio.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(empleadoServicioRepository.findConServicioDeEmpleado(any(), any())).thenReturn(List.of());
    }

    private static EmpleadoCrearRequest crear(RolSistema rol) {
        return new EmpleadoCrearRequest(" Ana Ruiz ", "  Ana@Estetica.COM ", " ", PASSWORD, rol, " Uñas ");
    }

    private static EmpleadoActualizarRequest actualizar(RolSistema rol) {
        return new EmpleadoActualizarRequest(" Nombre Nuevo ", "", rol, null);
    }

    // ------------------------------------------------------------------
    // Listado
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("listar / obtener")
    class ListarObtener {

        @Test
        void debeListarUsuariosDelNegocioConSusServiciosAsignados() {
            Servicio s = Fixtures.servicio(negocio, "Corte", 30);
            when(empleadoServicioRepository.findConServicioDeNegocio(negocio.getId()))
                    .thenReturn(List.of(Fixtures.habilitacion(empleado, s)));
            when(usuarioNegocioRepository.findByNegocioIdOrderByNombreCompletoAsc(negocio.getId()))
                    .thenReturn(List.of(adminActual, empleado));

            List<EmpleadoResponse> r = service.listar();

            assertThat(r).hasSize(2);
            assertThat(r.get(0).servicios()).isEmpty();
            assertThat(r.get(1).servicios()).extracting(ServicioAsignadoResponse::servicioId)
                    .containsExactly(s.getId());
        }

        @Test
        void debeObtenerEmpleadoDelNegocio() {
            assertThat(service.obtener(empleado.getId()).id()).isEqualTo(empleado.getId());
        }

        @Test
        void aislamientoMultiTenantEmpleadoDeOtroNegocioEsNoEncontrado() {
            UUID ajeno = UUID.randomUUID();
            when(usuarioNegocioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.obtener(ajeno)).isInstanceOf(RecursoNoEncontradoException.class);
        }
    }

    // ------------------------------------------------------------------
    // Alta
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("crear")
    class Crear {

        @Test
        void debeCrearUsuarioActivoConEmailNormalizadoYPasswordBcrypt() {
            when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
            when(authService.emailRegistrado("ana@estetica.com")).thenReturn(false);
            when(usuarioNegocioRepository.saveAndFlush(any(UsuarioNegocio.class))).thenAnswer(inv -> {
                UsuarioNegocio u = inv.getArgument(0);
                u.setId(UUID.randomUUID());
                return u;
            });

            EmpleadoResponse r = service.crear(crear(RolSistema.EMPLEADO));

            ArgumentCaptor<UsuarioNegocio> captor = ArgumentCaptor.forClass(UsuarioNegocio.class);
            verify(usuarioNegocioRepository).saveAndFlush(captor.capture());
            UsuarioNegocio u = captor.getValue();
            assertThat(u.getNegocio()).isSameAs(negocio);
            assertThat(u.getEmail()).isEqualTo("ana@estetica.com");
            assertThat(u.getNombreCompleto()).isEqualTo("Ana Ruiz");
            assertThat(u.getTelefono()).isNull();
            assertThat(u.getEspecializacion()).isEqualTo("Uñas");
            assertThat(u.getRol()).isEqualTo(RolSistema.EMPLEADO);
            assertThat(u.isActivo()).isTrue();
            assertThat(u.getPasswordHash()).isNotEqualTo(PASSWORD).startsWith("$2");
            assertThat(passwordEncoder.matches(PASSWORD, u.getPasswordHash())).isTrue();
            assertThat(r.servicios()).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(value = RolSistema.class, names = {"OWNER", "CLIENTE"})
        void debeRechazarRolesQueNoSonDeNegocioSinTocarRepositorios(RolSistema rol) {
            assertThatThrownBy(() -> service.crear(crear(rol)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(EmpleadoService.CODIGO_ROL_INVALIDO);
            verifyNoInteractions(negocioRepository, authService);
            verify(usuarioNegocioRepository, never()).saveAndFlush(any());
        }

        @Test
        void debeRechazarEmailYaRegistradoEnCualquierCuentaSinGuardar() {
            when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
            when(authService.emailRegistrado(anyString())).thenReturn(true);

            assertThatThrownBy(() -> service.crear(crear(RolSistema.ADMIN)))
                    .isInstanceOf(EmailYaRegistradoException.class);
            verify(usuarioNegocioRepository, never()).saveAndFlush(any());
        }

        @Test
        void debeTraducirViolacionDeUnicidadEnCarreraAEmailYaRegistrado() {
            when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
            when(authService.emailRegistrado(anyString())).thenReturn(false);
            when(usuarioNegocioRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk"));

            assertThatThrownBy(() -> service.crear(crear(RolSistema.EMPLEADO)))
                    .isInstanceOf(EmailYaRegistradoException.class);
        }

        @Test
        void debeLanzarNoEncontradoSiElNegocioDelTokenNoExiste() {
            when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.crear(crear(RolSistema.EMPLEADO)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(usuarioNegocioRepository, never()).saveAndFlush(any());
        }
    }

    // ------------------------------------------------------------------
    // Edición y salvaguardas de ADMIN
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("actualizar")
    class Actualizar {

        @Test
        void debeActualizarDatosDelEmpleado() {
            EmpleadoResponse r = service.actualizar(empleado.getId(), actualizar(RolSistema.EMPLEADO));

            assertThat(r.nombreCompleto()).isEqualTo("Nombre Nuevo");
            assertThat(r.telefono()).isNull();
            verify(usuarioNegocioRepository).save(empleado);
            verify(usuarioNegocioRepository, never()).countByNegocioIdAndRolAndActivoTrue(any(), any());
        }

        @Test
        void debePermitirPromoverEmpleadoAAdmin() {
            assertThat(service.actualizar(empleado.getId(), actualizar(RolSistema.ADMIN)).rol())
                    .isEqualTo(RolSistema.ADMIN);
        }

        @Test
        void noDebePermitirQuitarseElRolAdminASiMismo() {
            assertThatThrownBy(() -> service.actualizar(adminActual.getId(), actualizar(RolSistema.EMPLEADO)))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting("codigo").isEqualTo(EmpleadoService.CODIGO_AUTOGESTION_NO_PERMITIDA);
            assertThat(adminActual.getRol()).isEqualTo(RolSistema.ADMIN);
            verify(usuarioNegocioRepository, never()).save(any());
        }

        @Test
        void noDebeQuitarElRolAlUltimoAdminActivo() {
            UsuarioNegocio otroAdmin = Fixtures.usuario(negocio, "Otro Admin", RolSistema.ADMIN);
            when(usuarioNegocioRepository.findByIdAndNegocioId(otroAdmin.getId(), negocio.getId()))
                    .thenReturn(Optional.of(otroAdmin));
            when(usuarioNegocioRepository.countByNegocioIdAndRolAndActivoTrue(negocio.getId(), RolSistema.ADMIN))
                    .thenReturn(1L);

            assertThatThrownBy(() -> service.actualizar(otroAdmin.getId(), actualizar(RolSistema.EMPLEADO)))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting("codigo").isEqualTo(EmpleadoService.CODIGO_ULTIMO_ADMIN);
            verify(usuarioNegocioRepository, never()).save(any());
        }

        @Test
        void debeQuitarElRolAOtroAdminSiQuedaAlMenosUnAdminActivo() {
            UsuarioNegocio otroAdmin = Fixtures.usuario(negocio, "Otro Admin", RolSistema.ADMIN);
            when(usuarioNegocioRepository.findByIdAndNegocioId(otroAdmin.getId(), negocio.getId()))
                    .thenReturn(Optional.of(otroAdmin));
            when(usuarioNegocioRepository.countByNegocioIdAndRolAndActivoTrue(negocio.getId(), RolSistema.ADMIN))
                    .thenReturn(2L);

            assertThat(service.actualizar(otroAdmin.getId(), actualizar(RolSistema.EMPLEADO)).rol())
                    .isEqualTo(RolSistema.EMPLEADO);
        }

        @Test
        void debePermitirDegradarAdminInactivoAunqueHayaUnSoloAdminActivo() {
            UsuarioNegocio adminInactivo = Fixtures.usuario(negocio, "Admin Inactivo", RolSistema.ADMIN);
            adminInactivo.setActivo(false);
            when(usuarioNegocioRepository.findByIdAndNegocioId(adminInactivo.getId(), negocio.getId()))
                    .thenReturn(Optional.of(adminInactivo));
            when(usuarioNegocioRepository.countByNegocioIdAndRolAndActivoTrue(negocio.getId(), RolSistema.ADMIN))
                    .thenReturn(1L);

            assertThat(service.actualizar(adminInactivo.getId(), actualizar(RolSistema.EMPLEADO)).rol())
                    .isEqualTo(RolSistema.EMPLEADO);
        }

        @Test
        void debeRechazarRolInvalido() {
            assertThatThrownBy(() -> service.actualizar(empleado.getId(), actualizar(RolSistema.OWNER)))
                    .isInstanceOf(SolicitudInvalidaException.class);
            verify(usuarioNegocioRepository, never()).save(any());
        }

        @Test
        void aislamientoMultiTenantActualizarEmpleadoAjenoLanzaNoEncontradoSinEscrituras() {
            UUID ajeno = UUID.randomUUID();
            when(usuarioNegocioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.actualizar(ajeno, actualizar(RolSistema.EMPLEADO)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(usuarioNegocioRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("cambiarActivo")
    class CambiarActivo {

        @Test
        void noDebePermitirDesactivarseASiMismo() {
            assertThatThrownBy(() -> service.cambiarActivo(adminActual.getId(), false))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting("codigo").isEqualTo(EmpleadoService.CODIGO_AUTOGESTION_NO_PERMITIDA);
            assertThat(adminActual.isActivo()).isTrue();
            verify(usuarioNegocioRepository, never()).save(any());
        }

        @Test
        void noDebeDesactivarAlUltimoAdminActivo() {
            UsuarioNegocio otroAdmin = Fixtures.usuario(negocio, "Otro Admin", RolSistema.ADMIN);
            when(usuarioNegocioRepository.findByIdAndNegocioId(otroAdmin.getId(), negocio.getId()))
                    .thenReturn(Optional.of(otroAdmin));
            when(usuarioNegocioRepository.countByNegocioIdAndRolAndActivoTrue(negocio.getId(), RolSistema.ADMIN))
                    .thenReturn(1L);

            assertThatThrownBy(() -> service.cambiarActivo(otroAdmin.getId(), false))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting("codigo").isEqualTo(EmpleadoService.CODIGO_ULTIMO_ADMIN);
            verify(usuarioNegocioRepository, never()).save(any());
        }

        @Test
        void debeDesactivarOtroAdminSiQuedanAdminsActivos() {
            UsuarioNegocio otroAdmin = Fixtures.usuario(negocio, "Otro Admin", RolSistema.ADMIN);
            when(usuarioNegocioRepository.findByIdAndNegocioId(otroAdmin.getId(), negocio.getId()))
                    .thenReturn(Optional.of(otroAdmin));
            when(usuarioNegocioRepository.countByNegocioIdAndRolAndActivoTrue(negocio.getId(), RolSistema.ADMIN))
                    .thenReturn(2L);

            assertThat(service.cambiarActivo(otroAdmin.getId(), false).activo()).isFalse();
        }

        @Test
        void debeDesactivarEmpleadoSinContarAdmins() {
            assertThat(service.cambiarActivo(empleado.getId(), false).activo()).isFalse();
            verify(usuarioNegocioRepository, never()).countByNegocioIdAndRolAndActivoTrue(any(), any());
            verify(usuarioNegocioRepository).save(empleado);
        }

        @Test
        void debeReactivarEmpleado() {
            empleado.setActivo(false);

            assertThat(service.cambiarActivo(empleado.getId(), true).activo()).isTrue();
        }

        @Test
        void aislamientoMultiTenantDesactivarEmpleadoAjenoLanzaNoEncontradoSinEscrituras() {
            UUID ajeno = UUID.randomUUID();
            when(usuarioNegocioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.cambiarActivo(ajeno, false))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(usuarioNegocioRepository, never()).save(any());
        }
    }

    // ------------------------------------------------------------------
    // Asignación empleado <-> servicio
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("asignarServicio / quitarServicio")
    class Asignaciones {

        private Servicio servicio;

        @BeforeEach
        void setUpServicio() {
            servicio = Fixtures.servicio(negocio, "Corte", 30);
            lenient().when(servicioRepository.findByIdAndNegocioId(servicio.getId(), negocio.getId()))
                    .thenReturn(Optional.of(servicio));
        }

        @Test
        void debeAsignarServicioCreandoLaHabilitacionDelMismoNegocio() {
            when(empleadoServicioRepository.existeHabilitacion(negocio.getId(), empleado.getId(), servicio.getId()))
                    .thenReturn(false);

            service.asignarServicio(empleado.getId(), servicio.getId());

            ArgumentCaptor<EmpleadoServicio> captor = ArgumentCaptor.forClass(EmpleadoServicio.class);
            verify(empleadoServicioRepository).save(captor.capture());
            EmpleadoServicio es = captor.getValue();
            assertThat(es.getId().getEmpleadoId()).isEqualTo(empleado.getId());
            assertThat(es.getId().getServicioId()).isEqualTo(servicio.getId());
            assertThat(es.getNegocio()).isSameAs(negocio);
        }

        @Test
        void asignarServicioYaAsignadoEsIdempotente() {
            when(empleadoServicioRepository.existeHabilitacion(negocio.getId(), empleado.getId(), servicio.getId()))
                    .thenReturn(true);
            when(empleadoServicioRepository.findConServicioDeEmpleado(negocio.getId(), empleado.getId()))
                    .thenReturn(List.of(Fixtures.habilitacion(empleado, servicio)));

            List<ServicioAsignadoResponse> r = service.asignarServicio(empleado.getId(), servicio.getId());

            assertThat(r).extracting(ServicioAsignadoResponse::servicioId).containsExactly(servicio.getId());
            verify(empleadoServicioRepository, never()).save(any());
        }

        @Test
        void debeRechazarAsignarServicioInactivo() {
            servicio.setActivo(false);

            assertThatThrownBy(() -> service.asignarServicio(empleado.getId(), servicio.getId()))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting("codigo").isEqualTo(EmpleadoService.CODIGO_SERVICIO_INACTIVO);
            verify(empleadoServicioRepository, never()).save(any());
        }

        @Test
        void aislamientoMultiTenantAsignarServicioDeOtroNegocioEsNoEncontradoSinEscrituras() {
            UUID servicioAjeno = UUID.randomUUID();
            when(servicioRepository.findByIdAndNegocioId(servicioAjeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.asignarServicio(empleado.getId(), servicioAjeno))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(empleadoServicioRepository, never()).save(any());
        }

        @Test
        void aislamientoMultiTenantAsignarAEmpleadoDeOtroNegocioEsNoEncontradoSinEscrituras() {
            UUID empleadoAjeno = UUID.randomUUID();
            when(usuarioNegocioRepository.findByIdAndNegocioId(empleadoAjeno, negocio.getId()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.asignarServicio(empleadoAjeno, servicio.getId()))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(empleadoServicioRepository, never()).save(any());
        }

        @Test
        void quitarServicioBorraLaHabilitacionYLasFranjasDelPar() {
            EmpleadoServicio es = Fixtures.habilitacion(empleado, servicio);
            when(empleadoServicioRepository.buscarHabilitacion(negocio.getId(), empleado.getId(), servicio.getId()))
                    .thenReturn(Optional.of(es));
            when(agendaEmpleadoRepository.eliminarDeEmpleadoYServicio(negocio.getId(), empleado.getId(),
                    servicio.getId())).thenReturn(2);

            service.quitarServicio(empleado.getId(), servicio.getId());

            verify(empleadoServicioRepository).delete(es);
            verify(agendaEmpleadoRepository).eliminarDeEmpleadoYServicio(negocio.getId(), empleado.getId(),
                    servicio.getId());
        }

        @Test
        void quitarServicioNoAsignadoLanzaNoEncontradoSinBorrarNada() {
            when(empleadoServicioRepository.buscarHabilitacion(negocio.getId(), empleado.getId(), servicio.getId()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.quitarServicio(empleado.getId(), servicio.getId()))
                    .isInstanceOf(RecursoNoEncontradoException.class)
                    .extracting("codigo").isEqualTo(EmpleadoService.CODIGO_ASIGNACION_NO_ENCONTRADA);
            verify(empleadoServicioRepository, never()).delete(any());
            verifyNoInteractions(agendaEmpleadoRepository);
        }

        @Test
        void aislamientoMultiTenantQuitarServicioDeOtroNegocioNoBorraNada() {
            UUID servicioAjeno = UUID.randomUUID();
            when(servicioRepository.findByIdAndNegocioId(servicioAjeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.quitarServicio(empleado.getId(), servicioAjeno))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(empleadoServicioRepository, never()).delete(any());
            verifyNoInteractions(agendaEmpleadoRepository);
        }

        @Test
        void debeListarServiciosDelEmpleado() {
            when(empleadoServicioRepository.findConServicioDeEmpleado(negocio.getId(), empleado.getId()))
                    .thenReturn(List.of(Fixtures.habilitacion(empleado, servicio)));

            assertThat(service.listarServicios(empleado.getId())).singleElement()
                    .satisfies(s -> assertThat(s.nombre()).isEqualTo("Corte"));
        }

        @Test
        void aislamientoMultiTenantListarServiciosDeEmpleadoAjenoEsNoEncontrado() {
            UUID ajeno = UUID.randomUUID();
            when(usuarioNegocioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listarServicios(ajeno)).isInstanceOf(RecursoNoEncontradoException.class);
            verify(empleadoServicioRepository, never()).findConServicioDeEmpleado(any(), any());
        }
    }

    // ------------------------------------------------------------------
    // Portal público
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("listarPrestadoresPublicos")
    class Prestadores {

        @Test
        void debeListarPrestadoresActivosSinDatosDeContacto() {
            Servicio s = Fixtures.servicio(negocio, "Corte", 30);
            empleado.setEspecializacion("Barbería");
            when(servicioService.buscarActivoPublico(negocio.getId(), s.getId())).thenReturn(s);
            when(usuarioNegocioRepository.findPrestadoresActivos(negocio.getId(), s.getId()))
                    .thenReturn(List.of(empleado));

            List<PrestadorPublicoResponse> r = service.listarPrestadoresPublicos(negocio.getId(), s.getId());

            assertThat(r).containsExactly(
                    new PrestadorPublicoResponse(empleado.getId(), "Martin Diaz", "Barbería"));
        }

        @Test
        void servicioNoVisibleEnPortalPropagaNoEncontrado() {
            UUID servicioId = UUID.randomUUID();
            when(servicioService.buscarActivoPublico(negocio.getId(), servicioId))
                    .thenThrow(new RecursoNoEncontradoException("Servicio no encontrado."));

            assertThatThrownBy(() -> service.listarPrestadoresPublicos(negocio.getId(), servicioId))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(usuarioNegocioRepository, never()).findPrestadoresActivos(any(), any());
        }
    }
}
