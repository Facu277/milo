package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.RolSistema;
import com.milo.domain.enums.TipoNotificacion;
import com.milo.dto.notificacion.RecordatorioSimulacionResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.MiloException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.repository.NotificacionSimuladaRepository;
import com.milo.repository.TurnoRepository;
import java.time.Clock;
import java.time.Duration;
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
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class Recordatorio48HsServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);
    private static final LocalDate EN_2_DIAS = HOY.plusDays(2);
    /** 10/12/2026 10:00 → ventana (12/12 10:00, 12/12 11:00]. */
    private static final Clock CLOCK = Fixtures.clockEn(HOY, LocalTime.of(10, 0));

    @Mock private TurnoRepository turnoRepository;
    @Mock private NotificacionSimuladaRepository notificacionRepository;
    @Mock private NotificacionSimuladaService notificacionService;
    @Mock private AuthContext authContext;

    private Recordatorio48HsService service;
    private Negocio negocio;
    private Servicio servicio;
    private UsuarioNegocio sofia;

    @BeforeEach
    void setUp() {
        service = conReloj(CLOCK);
        negocio = Fixtures.negocio(false);
        servicio = Fixtures.servicio(negocio, "Corte Clasico + Barba", null);
        sofia = Fixtures.usuario(negocio, "Lucas Sosa", RolSistema.EMPLEADO);
    }

    private Recordatorio48HsService conReloj(Clock clock) {
        return new Recordatorio48HsService(turnoRepository, notificacionRepository, notificacionService, authContext,
                clock);
    }

    private Turno turno(LocalDate fecha, String hora) {
        LocalTime inicio = LocalTime.parse(hora);
        return Fixtures.turno(negocio, sofia, servicio, fecha, hora, inicio.plusMinutes(45).toString(),
                EstadoTurno.CONFIRMADO);
    }

    @Nested
    @DisplayName("procesarVentana (scheduler)")
    class Ventana {

        @Test
        void soloNotificaLosTurnosDentroDeLaVentanaConBordes() {
            Turno exacto48 = turno(EN_2_DIAS, "10:00");
            Turno unMinutoDespues = turno(EN_2_DIAS, "10:01");
            Turno exacto49 = turno(EN_2_DIAS, "11:00");
            Turno pasado49 = turno(EN_2_DIAS, "11:01");
            Turno antes = turno(EN_2_DIAS, "09:00");
            when(turnoRepository.findCandidatosRecordatorio(EN_2_DIAS, EN_2_DIAS))
                    .thenReturn(List.of(antes, exacto48, unMinutoDespues, exacto49, pasado49));
            when(notificacionService.registrarRecordatorio48hs(any())).thenReturn(true);

            RecordatorioSimulacionResponse r = service.procesarVentana();

            assertThat(r.candidatos()).isEqualTo(2);
            assertThat(r.enviados()).isEqualTo(2);
            assertThat(r.omitidos()).isZero();
            assertThat(r.turnosNotificados()).containsExactly(unMinutoDespues.getId(), exacto49.getId());
            verify(notificacionService, never()).registrarRecordatorio48hs(exacto48.getId());
            verify(notificacionService, never()).registrarRecordatorio48hs(pasado49.getId());
            verify(notificacionService, never()).registrarRecordatorio48hs(antes.getId());
            assertThat(r.ventanaDesde().toInstant()).isEqualTo(CLOCK.instant().plus(Duration.ofHours(48)));
            assertThat(r.ventanaHasta().toInstant()).isEqualTo(CLOCK.instant().plus(Duration.ofHours(49)));
            verify(turnoRepository, never()).findCandidatosRecordatorioDeNegocio(any(), any(), any());
        }

        @Test
        void ventanaQueCruzaMedianocheConsultaAmbasFechas() {
            Recordatorio48HsService s = conReloj(Fixtures.clockEn(HOY, LocalTime.of(23, 30)));
            Turno pasadaMedianoche = turno(EN_2_DIAS.plusDays(1), "00:15");
            when(turnoRepository.findCandidatosRecordatorio(EN_2_DIAS, EN_2_DIAS.plusDays(1)))
                    .thenReturn(List.of(pasadaMedianoche));
            when(notificacionService.registrarRecordatorio48hs(pasadaMedianoche.getId())).thenReturn(true);

            RecordatorioSimulacionResponse r = s.procesarVentana();

            assertThat(r.turnosNotificados()).containsExactly(pasadaMedianoche.getId());
        }

        @Test
        void yaNotificadoSeCuentaComoOmitido() {
            Turno a = turno(EN_2_DIAS, "10:30");
            Turno b = turno(EN_2_DIAS, "10:45");
            when(turnoRepository.findCandidatosRecordatorio(any(), any())).thenReturn(List.of(a, b));
            when(notificacionService.registrarRecordatorio48hs(a.getId())).thenReturn(false);
            when(notificacionService.registrarRecordatorio48hs(b.getId())).thenReturn(true);

            RecordatorioSimulacionResponse r = service.procesarVentana();

            assertThat(r.candidatos()).isEqualTo(2);
            assertThat(r.enviados()).isEqualTo(1);
            assertThat(r.omitidos()).isEqualTo(1);
            assertThat(r.turnosNotificados()).containsExactly(b.getId());
        }

        @Test
        void violacionDelIndiceUnicoSeCuentaComoOmitidoSinCortarLaPasada() {
            Turno a = turno(EN_2_DIAS, "10:15");
            Turno b = turno(EN_2_DIAS, "10:30");
            when(turnoRepository.findCandidatosRecordatorio(any(), any())).thenReturn(List.of(a, b));
            when(notificacionService.registrarRecordatorio48hs(a.getId())).thenThrow(ReglasTurnoTest.violacion("23505",
                    "duplicate key value violates unique constraint \"uk_notificaciones_recordatorio_48hs\""));
            when(notificacionService.registrarRecordatorio48hs(b.getId())).thenReturn(true);

            RecordatorioSimulacionResponse r = service.procesarVentana();

            assertThat(r.omitidos()).isEqualTo(1);
            assertThat(r.enviados()).isEqualTo(1);
            assertThat(r.turnosNotificados()).containsExactly(b.getId());
        }

        @Test
        void otraViolacionDeIntegridadSePropaga() {
            Turno a = turno(EN_2_DIAS, "10:15");
            when(turnoRepository.findCandidatosRecordatorio(any(), any())).thenReturn(List.of(a));
            DataIntegrityViolationException otra = ReglasTurnoTest.violacion("23503", "fk_notificaciones_turno");
            when(notificacionService.registrarRecordatorio48hs(a.getId())).thenThrow(otra);

            assertThatThrownBy(() -> service.procesarVentana()).isSameAs(otra);
        }

        @Test
        void turnoEnEsperaQueLlegaComoCandidatoNoSeCuentaComoEnviado() {
            Turno espera = turno(EN_2_DIAS, "10:30");
            espera.setCanceladoPor(CanceladoPor.EMPLEADO);
            when(turnoRepository.findCandidatosRecordatorio(any(), any())).thenReturn(List.of(espera));
            when(notificacionService.registrarRecordatorio48hs(espera.getId())).thenReturn(false);

            RecordatorioSimulacionResponse r = service.procesarVentana();

            assertThat(r.enviados()).isZero();
            assertThat(r.turnosNotificados()).isEmpty();
        }

        @Test
        void sinCandidatosNoNotifica() {
            when(turnoRepository.findCandidatosRecordatorio(any(), any())).thenReturn(List.of());

            RecordatorioSimulacionResponse r = service.procesarVentana();

            assertThat(r.candidatos()).isZero();
            verifyNoInteractions(notificacionService);
        }
    }

    @Nested
    @DisplayName("simularDisparo (ADMIN)")
    class DisparoManual {

        @BeforeEach
        void login() {
            when(authContext.negocioIdActual()).thenReturn(negocio.getId());
        }

        @Test
        void sinTurnoProcesaLaVentanaSoloDelNegocioDelAdmin() {
            Turno t = turno(EN_2_DIAS, "10:30");
            when(turnoRepository.findCandidatosRecordatorioDeNegocio(negocio.getId(), EN_2_DIAS, EN_2_DIAS))
                    .thenReturn(List.of(t));
            when(notificacionService.registrarRecordatorio48hs(t.getId())).thenReturn(true);

            RecordatorioSimulacionResponse r = service.simularDisparo(null);

            assertThat(r.turnosNotificados()).containsExactly(t.getId());
            verify(turnoRepository, never()).findCandidatosRecordatorio(any(), any());
        }

        @Test
        void turnoPuntualFueraDeVentanaConMasDe48HsSeEnvia() {
            Turno t = turno(HOY.plusDays(3), "21:00");
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));
            when(notificacionRepository.existsByTurnoIdAndTipoEvento(t.getId(), TipoNotificacion.RECORDATORIO_48HS))
                    .thenReturn(false);
            when(notificacionService.registrarRecordatorio48hs(t.getId())).thenReturn(true);

            RecordatorioSimulacionResponse r = service.simularDisparo(t.getId());

            assertThat(r).isEqualTo(new RecordatorioSimulacionResponse(null, null, 1, 1, 0, List.of(t.getId())));
        }

        @Test
        void turnoPuntualConExactamente48HsSeEnvia() {
            Turno t = turno(EN_2_DIAS, "10:00");
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));
            when(notificacionService.registrarRecordatorio48hs(t.getId())).thenReturn(true);

            assertThat(service.simularDisparo(t.getId()).enviados()).isEqualTo(1);
        }

        @Test
        void turnoPuntualCon47h59m59sSeRechaza() {
            Recordatorio48HsService s = conReloj(Fixtures.clockEn(HOY, LocalTime.of(10, 0, 1)));
            Turno t = turno(EN_2_DIAS, "10:00");
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> s.simularDisparo(t.getId()))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(Recordatorio48HsService.CODIGO_RECORDATORIO_NO_APLICA);
            verifyNoInteractions(notificacionService);
        }

        @Test
        void turnoDeOtroNegocioResponde404() {
            UUID ajeno = UUID.randomUUID();
            when(turnoRepository.findConDetalleByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.simularDisparo(ajeno)).isInstanceOf(RecursoNoEncontradoException.class);
            verifyNoInteractions(notificacionService);
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = "CONFIRMADO", mode = EnumSource.Mode.EXCLUDE)
        void turnoNoConfirmadoSeRechaza(EstadoTurno estado) {
            Turno t = turno(HOY.plusDays(3), "10:00");
            t.setEstado(estado);
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.simularDisparo(t.getId()))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(Recordatorio48HsService.CODIGO_RECORDATORIO_NO_APLICA);
            verifyNoInteractions(notificacionService);
        }

        @Test
        void turnoEsperandoDecisionSeRechaza() {
            Turno t = turno(HOY.plusDays(3), "10:00");
            t.setCanceladoPor(CanceladoPor.ADMIN);
            t.setMotivoCancelacion("Corte de luz");
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.simularDisparo(t.getId()))
                    .isInstanceOf(ReglaNegocioException.class)
                    .hasMessageContaining("imprevisto");
            verifyNoInteractions(notificacionService);
        }

        @Test
        void recordatorioYaEnviadoEsConflicto() {
            Turno t = turno(HOY.plusDays(3), "10:00");
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));
            when(notificacionRepository.existsByTurnoIdAndTipoEvento(t.getId(), TipoNotificacion.RECORDATORIO_48HS))
                    .thenReturn(true);

            assertThatThrownBy(() -> service.simularDisparo(t.getId()))
                    .isInstanceOf(ConflictoException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(Recordatorio48HsService.CODIGO_RECORDATORIO_YA_ENVIADO);
            verifyNoInteractions(notificacionService);
        }

        @Test
        void carreraConOtraEjecucionTambienEsConflicto() {
            Turno t = turno(HOY.plusDays(3), "10:00");
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));
            when(notificacionService.registrarRecordatorio48hs(t.getId())).thenThrow(ReglasTurnoTest.violacion("23505",
                    "uk_notificaciones_recordatorio_48hs"));

            assertThatThrownBy(() -> service.simularDisparo(t.getId())).isInstanceOf(ConflictoException.class);
        }

        @Test
        void turnoQueDejoDeAplicarAlRegistrarEsConflicto() {
            Turno t = turno(HOY.plusDays(3), "10:00");
            when(turnoRepository.findConDetalleByIdAndNegocioId(t.getId(), negocio.getId())).thenReturn(Optional.of(t));
            when(notificacionService.registrarRecordatorio48hs(t.getId())).thenReturn(false);

            assertThatThrownBy(() -> service.simularDisparo(t.getId())).isInstanceOf(ConflictoException.class);
        }
    }

    @Test
    void constantesDeLaVentana() {
        assertThat(Recordatorio48HsService.INICIO_VENTANA).isEqualTo(Duration.ofHours(48));
        assertThat(Recordatorio48HsService.FIN_VENTANA).isEqualTo(Duration.ofHours(49));
        assertThat(OffsetDateTime.now(CLOCK).getHour()).isEqualTo(10);
    }
}
