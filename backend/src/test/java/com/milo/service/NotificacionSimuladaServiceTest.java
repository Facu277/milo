package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.milo.config.ReservaProperties;
import com.milo.config.security.AuthContext;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.Cliente;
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
import com.milo.dto.comun.PaginaResponse;
import com.milo.dto.notificacion.AccionNotificacion;
import com.milo.dto.notificacion.NotificacionResponse;
import com.milo.exception.AccesoDenegadoException;
import com.milo.repository.NotificacionSimuladaRepository;
import com.milo.repository.TurnoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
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
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class NotificacionSimuladaServiceTest {

    @Mock private NotificacionProvider provider;
    @Mock private NotificacionSimuladaRepository notificacionRepository;
    @Mock private TurnoRepository turnoRepository;
    @Mock private AuthContext authContext;

    private NotificacionSimuladaService service;
    private Negocio negocio;
    private Cliente cliente;
    private UsuarioNegocio sofia;
    private Turno turno;

    @BeforeEach
    void setUp() {
        service = new NotificacionSimuladaService(provider, notificacionRepository, turnoRepository,
                new ReservaProperties(15, 48, 3), authContext);
        negocio = Fixtures.negocio(true);
        negocio.setNombre("Estudio Estético Belgrano");
        negocio.setDireccionLocal("Av. Cabildo 2140, Piso 2, CABA, Argentina");
        Servicio servicio = Fixtures.servicio(negocio, "Limpieza Facial Profunda", 60);
        servicio.setMontoArs(new BigDecimal("28500"));
        sofia = Fixtures.usuario(negocio, "Sofía Méndez", RolSistema.EMPLEADO);
        cliente = Fixtures.cliente("Juan Ignacio Pérez", false);
        cliente.setEmail("juan.perez@gmail.com");
        turno = Fixtures.turno(negocio, sofia, servicio, LocalDate.of(2026, 12, 12), "10:00", "11:00",
                EstadoTurno.CONFIRMADO);
        turno.setCodigoReserva("TRN-101");
        turno.setCliente(cliente);
        turno.setMetodoPago(MetodoPago.MERCADO_PAGO);
        turno.setMontoArs(new BigDecimal("28500"));
    }

    private MensajeNotificacion capturar() {
        ArgumentCaptor<MensajeNotificacion> captor = ArgumentCaptor.forClass(MensajeNotificacion.class);
        verify(provider).enviar(captor.capture());
        return captor.getValue();
    }

    // ------------------------------------------------------------------
    // Email 1
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Email 1 — Confirmación")
    class Confirmacion {

        @Test
        void asuntoExactoDelDoc03() {
            service.enviarConfirmacion(turno);

            assertThat(capturar().asunto())
                    .isEqualTo("Confirmación de tu turno en Estudio Estético Belgrano — Limpieza Facial Profunda");
        }

        @Test
        void seDirigeAlClienteConTipoYTurnoCorrectos() {
            service.enviarConfirmacion(turno);

            MensajeNotificacion m = capturar();
            assertThat(m.destinatarioEmail()).isEqualTo("juan.perez@gmail.com");
            assertThat(m.tipo()).isEqualTo(TipoNotificacion.CONFIRMACION_TURNO);
            assertThat(m.negocio()).isSameAs(negocio);
            assertThat(m.turno()).isSameAs(turno);
        }

        @Test
        void cuerpoIncluyeTodosLosDatosExigidosPorElDoc03() {
            service.enviarConfirmacion(turno);

            String cuerpo = capturar().cuerpoHtml();
            assertThat(cuerpo)
                    .contains("$ 28.500,00")
                    .contains("Mercado Pago")
                    .contains("sábado 12 de diciembre de 2026")
                    .contains("10:00 hs")
                    .contains("Sofía Méndez")
                    .contains("Av. Cabildo 2140, Piso 2, CABA, Argentina")
                    .contains("Limpieza Facial Profunda")
                    .contains("TRN-101")
                    .contains("48 horas")
                    .contains("no se devuelve el dinero abonado");
        }

        @Test
        void medioDePagoTransferencia() {
            turno.setMetodoPago(MetodoPago.TRANSFERENCIA);

            service.enviarConfirmacion(turno);

            assertThat(capturar().cuerpoHtml()).contains("Transferencia bancaria");
        }

        @Test
        void unicoBotonVerMiTurno() {
            service.enviarConfirmacion(turno);

            List<AccionNotificacion> acciones = capturar().acciones();
            assertThat(acciones).hasSize(1);
            AccionNotificacion a = acciones.get(0);
            assertThat(a.tipo()).isEqualTo(AccionNotificacion.VER_TURNO);
            assertThat(a.etiqueta()).isEqualTo("Ver mi turno");
            assertThat(a.turnoId()).isEqualTo(turno.getId());
            assertThat(a.ruta()).isEqualTo("/mis-turnos/" + turno.getId());
        }

        @Test
        void escapaElHtmlDeLosDatosDinamicos() {
            cliente.setNombreCompleto("<img src=x onerror=alert(1)>");
            sofia.setNombreCompleto("Sofía <b>Méndez</b>");

            service.enviarConfirmacion(turno);

            String cuerpo = capturar().cuerpoHtml();
            assertThat(cuerpo).doesNotContain("<img").doesNotContain("<b>Méndez");
            assertThat(cuerpo).contains("&lt;img src=x onerror=alert(1)&gt;").contains("Sofía &lt;b&gt;Méndez&lt;/b&gt;");
        }
    }

    // ------------------------------------------------------------------
    // Email 2
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Email 2 — Recordatorio 48 hs")
    class Recordatorio {

        @Test
        void registraElRecordatorioConAsuntoYBotonesDelDoc03() {
            when(turnoRepository.findConDetalleById(turno.getId())).thenReturn(Optional.of(turno));
            when(notificacionRepository.existsByTurnoIdAndTipoEvento(turno.getId(), TipoNotificacion.RECORDATORIO_48HS))
                    .thenReturn(false);

            assertThat(service.registrarRecordatorio48hs(turno.getId())).isTrue();

            MensajeNotificacion m = capturar();
            assertThat(m.tipo()).isEqualTo(TipoNotificacion.RECORDATORIO_48HS);
            assertThat(m.asunto()).isEqualTo("Recordatorio: Tu turno en Estudio Estético Belgrano es en 48 horas");
            assertThat(m.destinatarioEmail()).isEqualTo("juan.perez@gmail.com");
            assertThat(m.cuerpoHtml())
                    .contains("sábado 12 de diciembre de 2026")
                    .contains("10:00 hs")
                    .contains("Sofía Méndez")
                    .contains("Av. Cabildo 2140, Piso 2, CABA, Argentina")
                    .contains("Si cancelás este turno sin reprogramar, no se te devolverá el dinero abonado.");
            assertThat(m.acciones()).extracting(AccionNotificacion::tipo, AccionNotificacion::etiqueta)
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple(AccionNotificacion.REPROGRAMAR_TURNO, "Reprogramar Turno"),
                            org.assertj.core.groups.Tuple.tuple(AccionNotificacion.CANCELAR_TURNO, "Cancelar Turno"));
            AccionNotificacion cancelar = m.acciones().get(1);
            assertThat(cancelar.advertencia())
                    .isEqualTo("Si cancelás este turno sin reprogramar, no se te devolverá el dinero abonado.");
            assertThat(cancelar.metodoHttp()).isEqualTo("POST");
            assertThat(cancelar.endpoint()).isEqualTo("/api/v1/clientes/me/turnos/" + turno.getId() + "/cancelar");
            AccionNotificacion reprogramar = m.acciones().get(0);
            assertThat(reprogramar.advertencia()).isNull();
            assertThat(reprogramar.endpoint()).isEqualTo("/api/v1/clientes/me/turnos/" + turno.getId() + "/reprogramar");
        }

        @Test
        void escapaElNombreDelNegocioEnElCuerpo() {
            negocio.setNombre("Barbería & Club <Norte>");
            when(turnoRepository.findConDetalleById(turno.getId())).thenReturn(Optional.of(turno));

            service.registrarRecordatorio48hs(turno.getId());

            MensajeNotificacion m = capturar();
            assertThat(m.cuerpoHtml()).contains("Barbería &amp; Club &lt;Norte&gt;").doesNotContain("<Norte>");
            assertThat(m.asunto()).isEqualTo("Recordatorio: Tu turno en Barbería & Club <Norte> es en 48 horas");
        }

        @Test
        void noDuplicaSiYaExisteElRecordatorio() {
            when(turnoRepository.findConDetalleById(turno.getId())).thenReturn(Optional.of(turno));
            when(notificacionRepository.existsByTurnoIdAndTipoEvento(turno.getId(), TipoNotificacion.RECORDATORIO_48HS))
                    .thenReturn(true);

            assertThat(service.registrarRecordatorio48hs(turno.getId())).isFalse();
            verifyNoInteractions(provider);
        }

        @Test
        void turnoInexistenteNoSeNotifica() {
            UUID id = UUID.randomUUID();
            when(turnoRepository.findConDetalleById(id)).thenReturn(Optional.empty());

            assertThat(service.registrarRecordatorio48hs(id)).isFalse();
            verifyNoInteractions(provider);
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = "CONFIRMADO", mode = EnumSource.Mode.EXCLUDE)
        void soloTurnosConfirmados(EstadoTurno estado) {
            turno.setEstado(estado);
            when(turnoRepository.findConDetalleById(turno.getId())).thenReturn(Optional.of(turno));

            assertThat(service.registrarRecordatorio48hs(turno.getId())).isFalse();
            verifyNoInteractions(provider);
            verify(notificacionRepository, never()).existsByTurnoIdAndTipoEvento(any(), any());
        }

        @Test
        void salteaTurnosEsperandoDecisionPorEmergencia() {
            turno.setCanceladoPor(CanceladoPor.EMPLEADO);
            turno.setMotivoCancelacion("Fiebre");
            when(turnoRepository.findConDetalleById(turno.getId())).thenReturn(Optional.of(turno));

            assertThat(service.registrarRecordatorio48hs(turno.getId())).isFalse();
            verifyNoInteractions(provider);
        }

        @Test
        void laViolacionDelIndiceUnicoSePropagaAlLlamador() {
            when(turnoRepository.findConDetalleById(turno.getId())).thenReturn(Optional.of(turno));
            DataIntegrityViolationException dup = ReglasTurnoTest.violacion("23505",
                    "uk_notificaciones_recordatorio_48hs");
            doThrow(dup).when(provider).enviar(any());

            assertThatThrownBy(() -> service.registrarRecordatorio48hs(turno.getId())).isSameAs(dup);
        }
    }

    // ------------------------------------------------------------------
    // Email 3
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Email 3 — Cancelación por imprevisto")
    class Imprevisto {

        @BeforeEach
        void emergencia() {
            turno.setCanceladoPor(CanceladoPor.EMPLEADO);
            turno.setMotivoCancelacion("Fiebre alta");
        }

        @Test
        void asuntoYDestinatarioExactos() {
            service.enviarCancelacionPorImprevisto(turno);

            MensajeNotificacion m = capturar();
            assertThat(m.asunto()).isEqualTo("Aviso importante sobre tu turno en Estudio Estético Belgrano");
            assertThat(m.tipo()).isEqualTo(TipoNotificacion.CANCELACION_EMPLEADO);
            assertThat(m.destinatarioEmail()).isEqualTo("juan.perez@gmail.com");
        }

        @Test
        void informaElMotivoYElMontoAReembolsar() {
            service.enviarCancelacionPorImprevisto(turno);

            assertThat(capturar().cuerpoHtml()).contains("Fiebre alta").contains("$ 28.500,00").contains("100%");
        }

        @Test
        void ofreceLosDosBotonesDelDoc03() {
            service.enviarCancelacionPorImprevisto(turno);

            List<AccionNotificacion> acciones = capturar().acciones();
            assertThat(acciones).extracting(AccionNotificacion::tipo).containsExactly(
                    AccionNotificacion.REPROGRAMAR_SIN_CARGO, AccionNotificacion.CANCELAR_CON_REEMBOLSO);
            assertThat(acciones).extracting(AccionNotificacion::etiqueta).containsExactly(
                    "Reprogramar sin cargo", "Cancelar y recibir reembolso del 100%");
            assertThat(acciones.get(1).endpoint())
                    .isEqualTo("/api/v1/clientes/me/turnos/" + turno.getId() + "/cancelar-con-reembolso");
            assertThat(acciones).allSatisfy(a -> assertThat(a.turnoId()).isEqualTo(turno.getId()));
        }

        @Test
        void motivoConScriptSeEscapa() {
            turno.setMotivoCancelacion("<script>alert('x')</script>");

            service.enviarCancelacionPorImprevisto(turno);

            String cuerpo = capturar().cuerpoHtml();
            assertThat(cuerpo).doesNotContain("<script>").doesNotContain("</script>");
            assertThat(cuerpo).contains("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;");
        }
    }

    // ------------------------------------------------------------------
    // Bandeja por rol
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("listar (visibilidad por rol)")
    class Bandeja {

        private NotificacionSimulada notificacion() {
            NotificacionSimulada n = new NotificacionSimulada();
            n.setId(UUID.randomUUID());
            n.setNegocio(negocio);
            n.setTurno(turno);
            n.setDestinatarioEmail("juan.perez@gmail.com");
            n.setTipoEvento(TipoNotificacion.CONFIRMACION_TURNO);
            n.setAsunto("Asunto");
            n.setCuerpoHtml("<p>x</p>");
            n.setAccionesJson(BandejaSimuladaNotificacionProvider.serializar(List.of(new AccionNotificacion(
                    AccionNotificacion.VER_TURNO, "Ver mi turno", turno.getId(), "/mis-turnos/x", "GET", "/api", null))));
            n.setEnviadoAt(OffsetDateTime.parse("2026-12-10T10:00:00-03:00"));
            return n;
        }

        @Test
        void clienteVeSoloLosDirigidosASuEmailNormalizado() {
            when(authContext.usuarioActual()).thenReturn(new UsuarioAutenticado(cliente.getId(),
                    "  Juan.Perez@Gmail.com ", RolSistema.CLIENTE, null));
            NotificacionSimulada n = notificacion();
            when(notificacionRepository.findDeDestinatario(any(), any())).thenReturn(new PageImpl<>(List.of(n)));

            PaginaResponse<NotificacionResponse> r = service.listar(null, null);

            verify(notificacionRepository).findDeDestinatario(org.mockito.ArgumentMatchers.eq("juan.perez@gmail.com"),
                    any());
            verify(notificacionRepository, never()).findTodas(any());
            verify(notificacionRepository, never()).findByNegocioId(any(), any());
            NotificacionResponse nr = r.contenido().get(0);
            assertThat(nr.negocioId()).isEqualTo(negocio.getId());
            assertThat(nr.turnoId()).isEqualTo(turno.getId());
            assertThat(nr.codigoReserva()).isEqualTo("TRN-101");
            assertThat(nr.acciones()).extracting(AccionNotificacion::tipo).containsExactly(AccionNotificacion.VER_TURNO);
        }

        @Test
        void adminVeSoloLosDeSuNegocio() {
            UsuarioNegocio admin = Fixtures.usuario(negocio, "Lucia Fernandez", RolSistema.ADMIN);
            when(authContext.usuarioActual()).thenReturn(Fixtures.autenticado(admin));
            when(authContext.negocioIdActual()).thenReturn(negocio.getId());
            when(notificacionRepository.findByNegocioId(any(), any())).thenReturn(new PageImpl<>(List.of()));

            service.listar(0, 10);

            verify(notificacionRepository).findByNegocioId(org.mockito.ArgumentMatchers.eq(negocio.getId()), any());
            verify(notificacionRepository, never()).findTodas(any());
            verify(notificacionRepository, never()).findDeDestinatario(any(), any());
        }

        @Test
        void ownerVeTodas() {
            when(authContext.usuarioActual()).thenReturn(new UsuarioAutenticado(UUID.randomUUID(), "owner@milo.app",
                    RolSistema.OWNER, null));
            NotificacionSimulada sinTurno = notificacion();
            sinTurno.setTurno(null);
            when(notificacionRepository.findTodas(any())).thenReturn(new PageImpl<>(List.of(sinTurno)));

            PaginaResponse<NotificacionResponse> r = service.listar(null, null);

            assertThat(r.contenido()).hasSize(1);
            assertThat(r.contenido().get(0).turnoId()).isNull();
            assertThat(r.contenido().get(0).codigoReserva()).isNull();
        }

        @Test
        void ownerRecibeSoloMetadatosSinDatosDelCliente() {
            when(authContext.usuarioActual()).thenReturn(new UsuarioAutenticado(UUID.randomUUID(), "owner@milo.app",
                    RolSistema.OWNER, null));
            when(notificacionRepository.findTodas(any())).thenReturn(new PageImpl<>(List.of(notificacion())));

            NotificacionResponse n = service.listar(null, null).contenido().get(0);

            assertThat(n.destinatarioEmail()).isEqualTo("j***@gmail.com");
            assertThat(n.cuerpoHtml()).isNull();
            assertThat(n.acciones()).isEmpty();
            assertThat(n.asunto()).isNotNull();
            assertThat(n.turnoId()).isNotNull();
        }

        @Test
        void enmascararEmailCubreCasosBorde() {
            assertThat(NotificacionSimuladaService.enmascararEmail(null)).isNull();
            assertThat(NotificacionSimuladaService.enmascararEmail("sin-arroba")).isEqualTo("***");
            assertThat(NotificacionSimuladaService.enmascararEmail("@dominio.com")).isEqualTo("***");
            assertThat(NotificacionSimuladaService.enmascararEmail("a@b.com")).isEqualTo("a***@b.com");
        }

        @Test
        void empleadoRecibe403SinConsultarElRepositorio() {
            when(authContext.usuarioActual()).thenReturn(Fixtures.autenticado(sofia));

            assertThatThrownBy(() -> service.listar(null, null)).isInstanceOf(AccesoDenegadoException.class);
            verifyNoInteractions(notificacionRepository);
        }

        @Test
        void paginacionPorDefectoMasRecientesPrimero() {
            Pageable p = NotificacionSimuladaService.paginacion(null, null);
            assertThat(p.getPageNumber()).isZero();
            assertThat(p.getPageSize()).isEqualTo(NotificacionSimuladaService.TAMANIO_PAGINA_DEFECTO);
            assertThat(p.getSort().getOrderFor("enviadoAt").getDirection()).isEqualTo(Sort.Direction.DESC);
        }

        @Test
        void paginacionAcotaTamanioYPaginaNegativa() {
            Pageable p = NotificacionSimuladaService.paginacion(-3, 500);
            assertThat(p.getPageNumber()).isZero();
            assertThat(p.getPageSize()).isEqualTo(NotificacionSimuladaService.TAMANIO_PAGINA_MAXIMO);
            assertThat(NotificacionSimuladaService.paginacion(2, 0).getPageSize())
                    .isEqualTo(NotificacionSimuladaService.TAMANIO_PAGINA_DEFECTO);
        }
    }
}
