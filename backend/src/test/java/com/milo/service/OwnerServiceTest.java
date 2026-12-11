package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.milo.config.security.AuthContext;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.owner.CambioEstadoNegocioRequest;
import com.milo.dto.owner.MetricasGlobalesResponse;
import com.milo.dto.owner.NegocioDetalleOwnerResponse;
import com.milo.dto.owner.NegocioResumenOwnerResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.ClienteRepository;
import com.milo.repository.NegocioRepository;
import com.milo.repository.NotificacionSimuladaRepository;
import com.milo.repository.ServicioRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.UsuarioNegocioRepository;
import com.milo.repository.projection.ConteoPorEstado;
import com.milo.repository.projection.ConteoPorNegocio;
import com.milo.repository.projection.ConteoPorNegocioEstado;
import com.milo.repository.projection.MontoPorNegocio;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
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
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OwnerServiceTest {

    private static final Clock CLOCK = Fixtures.clockEn(LocalDate.of(2026, 12, 10), LocalTime.of(10, 0));

    @Mock
    private NegocioRepository negocioRepository;
    @Mock
    private UsuarioNegocioRepository usuarioNegocioRepository;
    @Mock
    private ServicioRepository servicioRepository;
    @Mock
    private TurnoRepository turnoRepository;
    @Mock
    private ClienteRepository clienteRepository;
    @Mock
    private ClienteNegocioRepository clienteNegocioRepository;
    @Mock
    private NotificacionSimuladaRepository notificacionSimuladaRepository;
    @Mock
    private AuthContext authContext;

    private OwnerService service;

    @BeforeEach
    void setUp() {
        service = new OwnerService(negocioRepository, usuarioNegocioRepository, servicioRepository, turnoRepository,
                clienteRepository, clienteNegocioRepository, notificacionSimuladaRepository, authContext, CLOCK);
        lenient().when(authContext.usuarioActualOpcional()).thenReturn(Optional.of(
                new UsuarioAutenticado(UUID.randomUUID(), "owner@milo.com", RolSistema.OWNER, null)));
    }

    // ------------------------------------------------------------------
    // Proyecciones de prueba
    // ------------------------------------------------------------------

    private static ConteoPorEstado conteo(EstadoTurno estado, long total) {
        return new ConteoPorEstado() {
            public EstadoTurno getEstado() {
                return estado;
            }

            public Long getTotal() {
                return total;
            }
        };
    }

    private static ConteoPorNegocio porNegocio(UUID negocioId, Long total) {
        return new ConteoPorNegocio() {
            public UUID getNegocioId() {
                return negocioId;
            }

            public Long getTotal() {
                return total;
            }
        };
    }

    private static ConteoPorNegocioEstado porNegocioEstado(UUID negocioId, EstadoTurno estado, long total) {
        return new ConteoPorNegocioEstado() {
            public UUID getNegocioId() {
                return negocioId;
            }

            public EstadoTurno getEstado() {
                return estado;
            }

            public Long getTotal() {
                return total;
            }
        };
    }

    private static MontoPorNegocio monto(UUID negocioId, String total) {
        return new MontoPorNegocio() {
            public UUID getNegocioId() {
                return negocioId;
            }

            public BigDecimal getTotal() {
                return total == null ? null : new BigDecimal(total);
            }
        };
    }

    private static Negocio negocio(String nombre, EstadoNegocio estado) {
        Negocio n = Fixtures.negocio(true);
        n.setNombre(nombre);
        n.setEstado(estado);
        if (estado == EstadoNegocio.DESHABILITADO) {
            n.setMotivoSuspension("Falta de pago");
        }
        return n;
    }

    private void stubDetalleVacio(Negocio n) {
        when(usuarioNegocioRepository.findByNegocioIdOrderByNombreCompletoAsc(n.getId())).thenReturn(List.of());
        when(servicioRepository.findByNegocioIdOrderByNombreAsc(n.getId())).thenReturn(List.of());
        when(turnoRepository.contarPorEstadoDeNegocio(n.getId())).thenReturn(List.of());
        when(turnoRepository.facturacionBrutaDeNegocio(n.getId())).thenReturn(BigDecimal.ZERO);
        when(clienteNegocioRepository.contarDeNegocio(n.getId())).thenReturn(0L);
    }

    // ------------------------------------------------------------------
    // Listado y detalle
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("listarNegocios / obtenerNegocio")
    class ListadoYDetalle {

        @Test
        void debeDevolverListaVaciaSinConsultarConteosCuandoNoHayNegocios() {
            when(negocioRepository.findAllByOrderByNombreAsc()).thenReturn(List.of());

            assertThat(service.listarNegocios()).isEmpty();

            verifyNoInteractions(usuarioNegocioRepository, servicioRepository, turnoRepository);
        }

        @Test
        void debeListarTodosLosNegociosConSusConteosYLosSeisEstadosDeTurno() {
            Negocio a = negocio("A Peluquería", EstadoNegocio.HABILITADO);
            Negocio b = negocio("B Spa", EstadoNegocio.DESHABILITADO);
            when(negocioRepository.findAllByOrderByNombreAsc()).thenReturn(List.of(a, b));
            when(usuarioNegocioRepository.contarPorNegocio(anyCollection()))
                    .thenReturn(List.of(porNegocio(a.getId(), 3L)));
            when(servicioRepository.contarPorNegocio(anyCollection()))
                    .thenReturn(List.of(porNegocio(a.getId(), 5L), porNegocio(b.getId(), 1L)));
            when(servicioRepository.contarActivosPorNegocio(anyCollection()))
                    .thenReturn(List.of(porNegocio(a.getId(), 4L)));
            when(turnoRepository.contarPorNegocioYEstado()).thenReturn(List.of(
                    porNegocioEstado(a.getId(), EstadoTurno.CONFIRMADO, 7),
                    porNegocioEstado(a.getId(), EstadoTurno.CANCELADO, 2)));

            List<NegocioResumenOwnerResponse> resultado = service.listarNegocios();

            assertThat(resultado).hasSize(2);
            NegocioResumenOwnerResponse ra = resultado.get(0);
            assertThat(ra.usuariosRegistrados()).isEqualTo(3);
            assertThat(ra.serviciosTotales()).isEqualTo(5);
            assertThat(ra.serviciosActivos()).isEqualTo(4);
            assertThat(ra.turnosTotales()).isEqualTo(9);
            assertThat(ra.turnosPorEstado()).hasSize(EstadoTurno.values().length)
                    .containsEntry(EstadoTurno.CONFIRMADO, 7L)
                    .containsEntry(EstadoTurno.PENDIENTE_PAGO, 0L);

            NegocioResumenOwnerResponse rb = resultado.get(1);
            assertThat(rb.estado()).isEqualTo(EstadoNegocio.DESHABILITADO);
            assertThat(rb.motivoSuspension()).isEqualTo("Falta de pago");
            assertThat(rb.usuariosRegistrados()).isZero();
            assertThat(rb.serviciosActivos()).isZero();
            assertThat(rb.turnosTotales()).isZero();
            assertThat(rb.turnosPorEstado()).hasSize(EstadoTurno.values().length).containsValue(0L);
        }

        @Test
        void debeLanzarNoEncontradoAlPedirDetalleDeNegocioInexistente() {
            UUID id = UUID.randomUUID();
            when(negocioRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.obtenerNegocio(id)).isInstanceOf(RecursoNoEncontradoException.class);
        }

        @Test
        void debeArmarDetalleConEmpleadosServiciosYVolumenSinExponerDatosDeCobro() {
            Negocio n = negocio("Estética", EstadoNegocio.HABILITADO);
            n.setCbuAlias("ESTETICA.MP");
            UsuarioNegocio admin = Fixtures.usuario(n, "Laura Gomez", RolSistema.ADMIN);
            Servicio s = Fixtures.servicio(n, "Limpieza facial", 60);
            when(negocioRepository.findById(n.getId())).thenReturn(Optional.of(n));
            when(usuarioNegocioRepository.findByNegocioIdOrderByNombreCompletoAsc(n.getId()))
                    .thenReturn(List.of(admin));
            when(servicioRepository.findByNegocioIdOrderByNombreAsc(n.getId())).thenReturn(List.of(s));
            when(turnoRepository.contarPorEstadoDeNegocio(n.getId())).thenReturn(List.of(
                    conteo(EstadoTurno.FINALIZADO, 4), conteo(EstadoTurno.REPROGRAMADO, 1)));
            when(turnoRepository.facturacionBrutaDeNegocio(n.getId())).thenReturn(null);
            when(clienteNegocioRepository.contarDeNegocio(n.getId())).thenReturn(12L);

            NegocioDetalleOwnerResponse detalle = service.obtenerNegocio(n.getId());

            assertThat(detalle.cobroConfigurado()).isTrue();
            assertThat(detalle.empleados()).singleElement()
                    .satisfies(e -> assertThat(e.rol()).isEqualTo(RolSistema.ADMIN));
            assertThat(detalle.servicios()).singleElement()
                    .satisfies(e -> assertThat(e.duracionMinutos()).isEqualTo(60));
            assertThat(detalle.volumen().turnosTotales()).isEqualTo(5);
            assertThat(detalle.volumen().facturacionBrutaArs()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(detalle.volumen().clientesEnCartera()).isEqualTo(12);
        }

        @Test
        void debeInformarCobroNoConfiguradoSinCbuAliasNiClaveMp() {
            Negocio n = negocio("Estética", EstadoNegocio.HABILITADO);
            when(negocioRepository.findById(n.getId())).thenReturn(Optional.of(n));
            stubDetalleVacio(n);

            assertThat(service.obtenerNegocio(n.getId()).cobroConfigurado()).isFalse();
        }
    }

    // ------------------------------------------------------------------
    // Habilitar / deshabilitar
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("cambiarEstado")
    class CambiarEstado {

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "   "})
        void debeExigirMotivoAlDeshabilitarYNoGuardar(String motivo) {
            Negocio n = negocio("Estética", EstadoNegocio.HABILITADO);
            when(negocioRepository.findById(n.getId())).thenReturn(Optional.of(n));

            assertThatThrownBy(() -> service.cambiarEstado(n.getId(),
                    new CambioEstadoNegocioRequest(EstadoNegocio.DESHABILITADO, motivo)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(OwnerService.CODIGO_MOTIVO_REQUERIDO);

            assertThat(n.getEstado()).isEqualTo(EstadoNegocio.HABILITADO);
            verify(negocioRepository, never()).save(any());
        }

        @Test
        void debeDeshabilitarRegistrandoElMotivoRecortado() {
            Negocio n = negocio("Estética", EstadoNegocio.HABILITADO);
            when(negocioRepository.findById(n.getId())).thenReturn(Optional.of(n));
            stubDetalleVacio(n);

            NegocioDetalleOwnerResponse r = service.cambiarEstado(n.getId(),
                    new CambioEstadoNegocioRequest(EstadoNegocio.DESHABILITADO, "  Falta de pago  "));

            ArgumentCaptor<Negocio> captor = ArgumentCaptor.forClass(Negocio.class);
            verify(negocioRepository).save(captor.capture());
            assertThat(captor.getValue().getEstado()).isEqualTo(EstadoNegocio.DESHABILITADO);
            assertThat(captor.getValue().getMotivoSuspension()).isEqualTo("Falta de pago");
            assertThat(r.estado()).isEqualTo(EstadoNegocio.DESHABILITADO);
            assertThat(r.motivoSuspension()).isEqualTo("Falta de pago");
        }

        @Test
        void debeHabilitarYLimpiarElMotivoDeSuspension() {
            Negocio n = negocio("Estética", EstadoNegocio.DESHABILITADO);
            when(negocioRepository.findById(n.getId())).thenReturn(Optional.of(n));
            stubDetalleVacio(n);

            service.cambiarEstado(n.getId(), new CambioEstadoNegocioRequest(EstadoNegocio.HABILITADO, "ignorado"));

            ArgumentCaptor<Negocio> captor = ArgumentCaptor.forClass(Negocio.class);
            verify(negocioRepository).save(captor.capture());
            assertThat(captor.getValue().getEstado()).isEqualTo(EstadoNegocio.HABILITADO);
            assertThat(captor.getValue().getMotivoSuspension()).isNull();
        }

        @ParameterizedTest
        @EnumSource(EstadoNegocio.class)
        void debeLanzarConflictoSiElNegocioYaEstaEnEseEstado(EstadoNegocio estado) {
            Negocio n = negocio("Estética", estado);
            when(negocioRepository.findById(n.getId())).thenReturn(Optional.of(n));

            assertThatThrownBy(() -> service.cambiarEstado(n.getId(), new CambioEstadoNegocioRequest(estado, "x")))
                    .isInstanceOf(ConflictoException.class)
                    .extracting("codigo").isEqualTo(OwnerService.CODIGO_ESTADO_SIN_CAMBIOS);
            verify(negocioRepository, never()).save(any());
        }

        @Test
        void debeLanzarNoEncontradoSinEscriturasSiElNegocioNoExiste() {
            UUID id = UUID.randomUUID();
            when(negocioRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.cambiarEstado(id,
                    new CambioEstadoNegocioRequest(EstadoNegocio.DESHABILITADO, "Fraude")))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(negocioRepository, never()).save(any());
        }
    }

    // ------------------------------------------------------------------
    // Métricas globales
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("obtenerMetricasGlobales")
    class Metricas {

        private void stubBase() {
            when(negocioRepository.countByEstado(EstadoNegocio.HABILITADO)).thenReturn(4L);
            when(negocioRepository.countByEstado(EstadoNegocio.DESHABILITADO)).thenReturn(1L);
            when(usuarioNegocioRepository.count()).thenReturn(10L);
            when(usuarioNegocioRepository.countByActivoTrue()).thenReturn(8L);
            when(clienteRepository.countByAnonimizadoFalse()).thenReturn(30L);
            when(notificacionSimuladaRepository.count()).thenReturn(55L);
        }

        @Test
        void debeContarComoProcesadosSoloConfirmadoEnCursoFinalizadoYCancelado() {
            stubBase();
            when(turnoRepository.contarPorEstado()).thenReturn(List.of(
                    conteo(EstadoTurno.PENDIENTE_PAGO, 100),
                    conteo(EstadoTurno.CONFIRMADO, 5),
                    conteo(EstadoTurno.EN_CURSO, 1),
                    conteo(EstadoTurno.FINALIZADO, 10),
                    conteo(EstadoTurno.REPROGRAMADO, 50),
                    conteo(EstadoTurno.CANCELADO, 3)));
            when(turnoRepository.facturacionBrutaGlobal()).thenReturn(new BigDecimal("150000.00"));
            when(turnoRepository.contarProcesadosPorNegocio()).thenReturn(List.of());
            when(turnoRepository.facturacionBrutaPorNegocio()).thenReturn(List.of());

            MetricasGlobalesResponse m = service.obtenerMetricasGlobales();

            assertThat(m.turnosProcesados()).isEqualTo(19);
            assertThat(m.turnosPorEstado()).hasSize(6).containsEntry(EstadoTurno.REPROGRAMADO, 50L);
            assertThat(m.negocios().total()).isEqualTo(5);
            assertThat(m.negocios().habilitados()).isEqualTo(4);
            assertThat(m.negocios().deshabilitados()).isEqualTo(1);
            assertThat(m.facturacionBrutaArs()).isEqualByComparingTo("150000.00");
            assertThat(m.usuariosNegocio().total()).isEqualTo(10);
            assertThat(m.usuariosNegocio().activos()).isEqualTo(8);
            assertThat(m.clientesRegistrados()).isEqualTo(30);
            assertThat(m.notificacionesSimuladas()).isEqualTo(55);
            assertThat(m.generadoEn()).isEqualTo(OffsetDateTime.now(CLOCK));
            assertThat(m.rankingNegocios()).isEmpty();
            verify(negocioRepository, never()).findAllByOrderByNombreAsc();
        }

        @Test
        void debeDevolverCerosYFacturacionCeroSinTurnos() {
            stubBase();
            when(turnoRepository.contarPorEstado()).thenReturn(List.of());
            when(turnoRepository.facturacionBrutaGlobal()).thenReturn(null);
            when(turnoRepository.contarProcesadosPorNegocio()).thenReturn(List.of());
            when(turnoRepository.facturacionBrutaPorNegocio()).thenReturn(List.of());

            MetricasGlobalesResponse m = service.obtenerMetricasGlobales();

            assertThat(m.turnosProcesados()).isZero();
            assertThat(m.turnosPorEstado()).hasSize(6).allSatisfy((k, v) -> assertThat(v).isZero());
            assertThat(m.facturacionBrutaArs()).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void debeOrdenarRankingPorTurnosLuegoFacturacionLuegoNombreYExcluirNegociosSinActividad() {
            stubBase();
            Negocio alfa = negocio("Alfa", EstadoNegocio.HABILITADO);
            Negocio beta = negocio("Beta", EstadoNegocio.HABILITADO);
            Negocio gama = negocio("Gama", EstadoNegocio.DESHABILITADO);
            Negocio delta = negocio("Delta", EstadoNegocio.HABILITADO);
            Negocio inactivo = negocio("Inactivo", EstadoNegocio.HABILITADO);
            when(turnoRepository.contarPorEstado()).thenReturn(List.of());
            when(turnoRepository.facturacionBrutaGlobal()).thenReturn(BigDecimal.ZERO);
            when(turnoRepository.contarProcesadosPorNegocio()).thenReturn(List.of(
                    porNegocio(alfa.getId(), 5L), porNegocio(beta.getId(), 5L), porNegocio(gama.getId(), 9L),
                    porNegocio(delta.getId(), 5L)));
            when(turnoRepository.facturacionBrutaPorNegocio()).thenReturn(List.of(
                    monto(alfa.getId(), "1000.00"), monto(beta.getId(), "2000.00"), monto(delta.getId(), "1000.00")));
            when(negocioRepository.findAllByOrderByNombreAsc())
                    .thenReturn(List.of(alfa, beta, delta, gama, inactivo));

            List<MetricasGlobalesResponse.RankingNegocio> ranking = service.obtenerMetricasGlobales().rankingNegocios();

            assertThat(ranking).extracting(MetricasGlobalesResponse.RankingNegocio::nombre)
                    .containsExactly("Gama", "Beta", "Alfa", "Delta");
            assertThat(ranking).extracting(MetricasGlobalesResponse.RankingNegocio::posicion)
                    .containsExactly(1, 2, 3, 4);
            assertThat(ranking.get(0).estado()).isEqualTo(EstadoNegocio.DESHABILITADO);
            assertThat(ranking.get(0).facturacionBrutaArs()).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void debeIncluirEnRankingNegocioConFacturacionAunqueSinTurnosProcesadosYLimitarloAlTop10() {
            stubBase();
            List<Negocio> negocios = new ArrayList<>();
            List<MontoPorNegocio> montos = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                Negocio n = negocio("N" + (char) ('a' + i), EstadoNegocio.HABILITADO);
                negocios.add(n);
                montos.add(monto(n.getId(), String.valueOf(1000 + i)));
            }
            montos.add(monto(UUID.randomUUID(), null));
            when(turnoRepository.contarPorEstado()).thenReturn(List.of());
            when(turnoRepository.facturacionBrutaGlobal()).thenReturn(BigDecimal.ZERO);
            when(turnoRepository.contarProcesadosPorNegocio()).thenReturn(List.of());
            when(turnoRepository.facturacionBrutaPorNegocio()).thenReturn(montos);
            when(negocioRepository.findAllByOrderByNombreAsc()).thenReturn(negocios);

            List<MetricasGlobalesResponse.RankingNegocio> ranking = service.obtenerMetricasGlobales().rankingNegocios();

            assertThat(ranking).hasSize(OwnerService.TAMANIO_RANKING);
            assertThat(ranking.get(0).nombre()).isEqualTo("Nl");
            assertThat(ranking.get(0).turnosProcesados()).isZero();
            assertThat(ranking.get(0).facturacionBrutaArs()).isEqualByComparingTo("1011");
        }

        @Test
        void losEstadosProcesadosDebenSerExactamenteLosDelDoc01() {
            assertThat(OwnerService.ESTADOS_PROCESADOS).containsExactlyInAnyOrder(
                    EstadoTurno.CONFIRMADO, EstadoTurno.EN_CURSO, EstadoTurno.FINALIZADO, EstadoTurno.CANCELADO);
        }
    }

    // ------------------------------------------------------------------
    // Contrato de facturación (JPQL en TurnoRepository; la suma la hace la BD)
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Contrato FACTURABLE de TurnoRepository")
    class ContratoFacturacion {

        private final String jpql = TurnoRepository.FACTURABLE.replaceAll("\\s+", " ");

        @Test
        void exigeSiempreReembolsadoFalse() {
            assertThat(jpql).startsWith("t.reembolsado = false and (");
        }

        @Test
        void sumaConfirmadoEnCursoYFinalizado() {
            assertThat(jpql).contains("t.estado in (" + TurnoRepository.ESTADO + "CONFIRMADO, "
                    + TurnoRepository.ESTADO + "EN_CURSO, " + TurnoRepository.ESTADO + "FINALIZADO)");
        }

        @Test
        void sumaCanceladoPagadoSalvoExpiracionDelSistema() {
            assertThat(jpql).contains("t.estado = " + TurnoRepository.ESTADO + "CANCELADO and t.metodoPago is not null "
                    + "and t.canceladoPor <> " + TurnoRepository.CANCELADO_POR + "SISTEMA_EXPIRACION");
        }

        @Test
        void noSumaReprogramadoNiPendientePago() {
            assertThat(jpql).doesNotContain("REPROGRAMADO").doesNotContain("PENDIENTE_PAGO");
        }
    }
}
