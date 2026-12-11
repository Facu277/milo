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
import com.milo.dto.publico.ServicioPublicoResponse;
import com.milo.dto.servicio.ServicioRequest;
import com.milo.dto.servicio.ServicioResponse;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.NegocioRepository;
import com.milo.repository.ServicioRepository;
import java.math.BigDecimal;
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

@ExtendWith(MockitoExtension.class)
class ServicioServiceTest {

    @Mock
    private ServicioRepository servicioRepository;
    @Mock
    private NegocioRepository negocioRepository;
    @Mock
    private NegocioService negocioService;
    @Mock
    private AuthContext authContext;

    private ServicioService service;
    private Negocio negocio;

    @BeforeEach
    void setUp() {
        service = new ServicioService(servicioRepository, negocioRepository, negocioService, authContext);
        negocio = Fixtures.negocio(true);
        lenient().when(authContext.negocioIdActual()).thenReturn(negocio.getId());
        lenient().when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
        lenient().when(servicioRepository.save(any(Servicio.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static ServicioRequest request(String monto, Integer duracion) {
        return new ServicioRequest("  Limpieza facial ", "  ", " Cosmetología ",
                monto == null ? null : new BigDecimal(monto), duracion);
    }

    // ------------------------------------------------------------------
    // Listado y obtención
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("listar / obtener")
    class ListarObtener {

        @Test
        void debeListarTodosLosServiciosDelNegocioCuandoNoSeFiltra() {
            Servicio s = Fixtures.servicio(negocio, "Corte", 30);
            when(servicioRepository.findByNegocioIdOrderByNombreAsc(negocio.getId())).thenReturn(List.of(s));

            assertThat(service.listar(null)).extracting(ServicioResponse::id).containsExactly(s.getId());
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void debeFiltrarPorEstadoActivo(boolean activo) {
            when(servicioRepository.findByNegocioIdAndActivoOrderByNombreAsc(negocio.getId(), activo))
                    .thenReturn(List.of());

            assertThat(service.listar(activo)).isEmpty();
            verify(servicioRepository, never()).findByNegocioIdOrderByNombreAsc(any());
        }

        @Test
        void debeObtenerServicioDelNegocio() {
            Servicio s = Fixtures.servicio(negocio, "Corte", 30);
            when(servicioRepository.findByIdAndNegocioId(s.getId(), negocio.getId())).thenReturn(Optional.of(s));

            ServicioResponse r = service.obtener(s.getId());

            assertThat(r.nombre()).isEqualTo("Corte");
            assertThat(r.duracionMinutos()).isEqualTo(30);
        }

        @Test
        void aislamientoMultiTenantServicioDeOtroNegocioEsNoEncontrado() {
            UUID ajeno = UUID.randomUUID();
            when(servicioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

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
        void debeCrearServicioActivoDelNegocioDelTokenConMontoEnDosDecimales() {
            ServicioResponse r = service.crear(request("15000", 60));

            ArgumentCaptor<Servicio> captor = ArgumentCaptor.forClass(Servicio.class);
            verify(servicioRepository).save(captor.capture());
            Servicio s = captor.getValue();
            assertThat(s.getNegocio()).isSameAs(negocio);
            assertThat(s.isActivo()).isTrue();
            assertThat(s.getNombre()).isEqualTo("Limpieza facial");
            assertThat(s.getDescripcion()).isNull();
            assertThat(s.getEspecializacion()).isEqualTo("Cosmetología");
            assertThat(s.getMontoArs()).isEqualTo(new BigDecimal("15000.00"));
            assertThat(s.getDuracionMinutos()).isEqualTo(60);
            assertThat(r.activo()).isTrue();
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"0", "0.00", "-1", "-15000"})
        void debeRechazarMontoNoPositivoSinGuardar(String monto) {
            assertThatThrownBy(() -> service.crear(request(monto, 60)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(ServicioService.CODIGO_MONTO_INVALIDO);
            verify(servicioRepository, never()).save(any());
        }

        @Test
        void debeAceptarMontoMinimoPositivo() {
            assertThat(service.crear(request("0.01", 60)).montoArs()).isEqualByComparingTo("0.01");
        }

        @Test
        void debeExigirDuracionEnModoDuracionFijaPorAdmin() {
            assertThatThrownBy(() -> service.crear(request("15000", null)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(ServicioService.CODIGO_DURACION_REQUERIDA);
            verify(servicioRepository, never()).save(any());
        }

        @Test
        void debePermitirServicioSinDuracionEnModoFlexible() {
            negocio.setDuracionDefinidaPorAdmin(false);

            assertThat(service.crear(request("15000", null)).duracionMinutos()).isNull();
        }

        @Test
        void debeLanzarNoEncontradoSiElNegocioDelTokenNoExiste() {
            when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.crear(request("15000", 60)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(servicioRepository, never()).save(any());
        }
    }

    // ------------------------------------------------------------------
    // Edición y baja lógica
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("actualizar / cambiarActivo")
    class ActualizarYBaja {

        @Test
        void debeActualizarServicioDelNegocio() {
            Servicio s = Fixtures.servicio(negocio, "Viejo", 30);
            when(servicioRepository.findByIdAndNegocioId(s.getId(), negocio.getId())).thenReturn(Optional.of(s));

            ServicioResponse r = service.actualizar(s.getId(), request("20000.5", 45));

            assertThat(r.nombre()).isEqualTo("Limpieza facial");
            assertThat(r.montoArs()).isEqualTo(new BigDecimal("20000.50"));
            assertThat(r.duracionMinutos()).isEqualTo(45);
            verify(servicioRepository).save(s);
        }

        @Test
        void aislamientoMultiTenantActualizarServicioAjenoLanzaNoEncontradoSinEscrituras() {
            UUID ajeno = UUID.randomUUID();
            when(servicioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.actualizar(ajeno, request("15000", 60)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(servicioRepository, never()).save(any());
        }

        @Test
        void debeRechazarQuitarLaDuracionEnModoFijoAlActualizar() {
            Servicio s = Fixtures.servicio(negocio, "Corte", 30);
            when(servicioRepository.findByIdAndNegocioId(s.getId(), negocio.getId())).thenReturn(Optional.of(s));

            assertThatThrownBy(() -> service.actualizar(s.getId(), request("15000", null)))
                    .isInstanceOf(SolicitudInvalidaException.class);
            assertThat(s.getDuracionMinutos()).isEqualTo(30);
            verify(servicioRepository, never()).save(any());
        }

        @Test
        void bajaLogicaMarcaInactivoYNuncaBorraFisicamente() {
            Servicio s = Fixtures.servicio(negocio, "Corte", 30);
            when(servicioRepository.findByIdAndNegocioId(s.getId(), negocio.getId())).thenReturn(Optional.of(s));

            ServicioResponse r = service.cambiarActivo(s.getId(), false);

            assertThat(r.activo()).isFalse();
            verify(servicioRepository).save(s);
            verify(servicioRepository, never()).delete(any());
            verify(servicioRepository, never()).deleteById(any());
        }

        @Test
        void debeRechazarReactivarServicioSinDuracionEnModoFijo() {
            Servicio s = Fixtures.servicio(negocio, "Corte", null);
            s.setActivo(false);
            when(servicioRepository.findByIdAndNegocioId(s.getId(), negocio.getId())).thenReturn(Optional.of(s));

            assertThatThrownBy(() -> service.cambiarActivo(s.getId(), true))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(ServicioService.CODIGO_DURACION_REQUERIDA);
            assertThat(s.isActivo()).isFalse();
            verify(servicioRepository, never()).save(any());
        }

        @Test
        void debeReactivarServicioConDuracion() {
            Servicio s = Fixtures.servicio(negocio, "Corte", 30);
            s.setActivo(false);
            when(servicioRepository.findByIdAndNegocioId(s.getId(), negocio.getId())).thenReturn(Optional.of(s));

            assertThat(service.cambiarActivo(s.getId(), true).activo()).isTrue();
        }

        @Test
        void aislamientoMultiTenantCambiarActivoDeServicioAjenoLanzaNoEncontradoSinEscrituras() {
            UUID ajeno = UUID.randomUUID();
            when(servicioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.cambiarActivo(ajeno, false))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(servicioRepository, never()).save(any());
        }
    }

    // ------------------------------------------------------------------
    // Portal público
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Portal público")
    class Publico {

        @Test
        void debeListarActivosConDuracionSoloEnModoFijo() {
            Servicio s = Fixtures.servicio(negocio, "Corte", 30);
            when(negocioService.buscarHabilitado(negocio.getId())).thenReturn(negocio);
            when(servicioRepository.findByNegocioIdAndActivoOrderByNombreAsc(negocio.getId(), true))
                    .thenReturn(List.of(s));

            List<ServicioPublicoResponse> fijo = service.listarPublicos(negocio.getId());
            negocio.setDuracionDefinidaPorAdmin(false);
            List<ServicioPublicoResponse> flexible = service.listarPublicos(negocio.getId());

            assertThat(fijo).singleElement().satisfies(p -> assertThat(p.duracionMinutos()).isEqualTo(30));
            assertThat(flexible).singleElement().satisfies(p -> assertThat(p.duracionMinutos()).isNull());
        }

        @Test
        void negocioDeshabilitadoNoExponeServicios() {
            UUID id = UUID.randomUUID();
            when(negocioService.buscarHabilitado(id)).thenThrow(new RecursoNoEncontradoException("Negocio no encontrado."));

            assertThatThrownBy(() -> service.listarPublicos(id)).isInstanceOf(RecursoNoEncontradoException.class);
            verifyNoInteractions(servicioRepository);
        }

        @Test
        void debeBuscarServicioActivoPublico() {
            Servicio s = Fixtures.servicio(negocio, "Corte", 30);
            when(negocioService.buscarHabilitado(negocio.getId())).thenReturn(negocio);
            when(servicioRepository.findByIdAndNegocioIdAndActivoTrue(s.getId(), negocio.getId()))
                    .thenReturn(Optional.of(s));

            assertThat(service.buscarActivoPublico(negocio.getId(), s.getId())).isSameAs(s);
        }

        @Test
        void servicioInactivoODeOtroNegocioEnPortalEsNoEncontrado() {
            UUID servicioId = UUID.randomUUID();
            when(negocioService.buscarHabilitado(negocio.getId())).thenReturn(negocio);
            when(servicioRepository.findByIdAndNegocioIdAndActivoTrue(servicioId, negocio.getId()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.buscarActivoPublico(negocio.getId(), servicioId))
                    .isInstanceOf(RecursoNoEncontradoException.class);
        }
    }
}
