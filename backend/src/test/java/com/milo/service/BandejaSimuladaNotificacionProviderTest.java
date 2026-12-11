package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.NotificacionSimulada;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.RolSistema;
import com.milo.domain.enums.TipoNotificacion;
import com.milo.dto.notificacion.AccionNotificacion;
import com.milo.repository.NotificacionSimuladaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class BandejaSimuladaNotificacionProviderTest {

    @Mock private NotificacionSimuladaRepository repository;

    private BandejaSimuladaNotificacionProvider provider;
    private Negocio negocio;
    private Turno turno;

    @BeforeEach
    void setUp() {
        provider = new BandejaSimuladaNotificacionProvider(repository);
        negocio = Fixtures.negocio(true);
        var servicio = Fixtures.servicio(negocio, "Limpieza", 60);
        var empleado = Fixtures.usuario(negocio, "Sofia Mendez", RolSistema.EMPLEADO);
        turno = Fixtures.turno(negocio, empleado, servicio, LocalDate.of(2026, 12, 12), "10:00", "11:00",
                EstadoTurno.CONFIRMADO);
    }

    private List<AccionNotificacion> acciones() {
        return List.of(
                new AccionNotificacion(AccionNotificacion.REPROGRAMAR_SIN_CARGO, "Reprogramar sin cargo", turno.getId(),
                        "/mis-turnos/" + turno.getId() + "/reprogramar", "POST", "/api/x/reprogramar", null),
                new AccionNotificacion(AccionNotificacion.CANCELAR_CON_REEMBOLSO, "Cancelar y recibir reembolso del 100%",
                        turno.getId(), "/mis-turnos/x", "POST", "/api/x/cancelar-con-reembolso", null));
    }

    @Test
    void persisteElEmailEnLaBandejaConAccionesEnJson() {
        when(repository.saveAndFlush(any(NotificacionSimulada.class))).thenAnswer(inv -> inv.getArgument(0));

        provider.enviar(new MensajeNotificacion(negocio, turno, "juan@cliente.test",
                TipoNotificacion.CANCELACION_EMPLEADO, "Aviso importante sobre tu turno en X", "<p>hola</p>", acciones()));

        ArgumentCaptor<NotificacionSimulada> captor = ArgumentCaptor.forClass(NotificacionSimulada.class);
        verify(repository).saveAndFlush(captor.capture());
        NotificacionSimulada n = captor.getValue();
        assertThat(n.getNegocio()).isSameAs(negocio);
        assertThat(n.getTurno()).isSameAs(turno);
        assertThat(n.getDestinatarioEmail()).isEqualTo("juan@cliente.test");
        assertThat(n.getTipoEvento()).isEqualTo(TipoNotificacion.CANCELACION_EMPLEADO);
        assertThat(n.getAsunto()).isEqualTo("Aviso importante sobre tu turno en X");
        assertThat(n.getCuerpoHtml()).isEqualTo("<p>hola</p>");
        assertThat(n.getAccionesJson())
                .startsWith("[")
                .contains("\"tipo\":\"REPROGRAMAR_SIN_CARGO\"")
                .contains("\"tipo\":\"CANCELAR_CON_REEMBOLSO\"")
                .contains("\"etiqueta\":\"Cancelar y recibir reembolso del 100%\"")
                .contains(turno.getId().toString());
        assertThat(BandejaSimuladaNotificacionProvider.deserializar(n.getAccionesJson())).isEqualTo(acciones());
    }

    @Test
    void asuntoLargoSeRecortaAlLargoDeLaColumna() {
        when(repository.saveAndFlush(any(NotificacionSimulada.class))).thenAnswer(inv -> inv.getArgument(0));

        provider.enviar(new MensajeNotificacion(negocio, null, "a@b.c", TipoNotificacion.CONFIRMACION_TURNO,
                "x".repeat(400), "<p/>", null));

        ArgumentCaptor<NotificacionSimulada> captor = ArgumentCaptor.forClass(NotificacionSimulada.class);
        verify(repository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getAsunto()).hasSize(BandejaSimuladaNotificacionProvider.MAX_ASUNTO).endsWith("…");
        assertThat(captor.getValue().getAccionesJson()).isEqualTo("[]");
        assertThat(captor.getValue().getTurno()).isNull();
    }

    @Test
    void laViolacionDeIntegridadSaleInmediatamente() {
        DataIntegrityViolationException dup = ReglasTurnoTest.violacion("23505", "uk_notificaciones_recordatorio_48hs");
        when(repository.saveAndFlush(any(NotificacionSimulada.class))).thenThrow(dup);

        assertThatThrownBy(() -> provider.enviar(new MensajeNotificacion(negocio, turno, "a@b.c",
                TipoNotificacion.RECORDATORIO_48HS, "s", "c", List.of()))).isSameAs(dup);
    }

    @Test
    void deserializarJsonVacioONuloDevuelveListaVacia() {
        assertThat(BandejaSimuladaNotificacionProvider.deserializar(null)).isEmpty();
        assertThat(BandejaSimuladaNotificacionProvider.deserializar("  ")).isEmpty();
        assertThat(BandejaSimuladaNotificacionProvider.serializar(null)).isEqualTo("[]");
    }

    @Test
    void mensajeExigeLosCamposObligatoriosYCopiaLasAcciones() {
        assertThatThrownBy(() -> new MensajeNotificacion(null, turno, "a@b.c", TipoNotificacion.RECORDATORIO_48HS,
                "s", "c", List.of())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new MensajeNotificacion(negocio, turno, null, TipoNotificacion.RECORDATORIO_48HS,
                "s", "c", List.of())).isInstanceOf(NullPointerException.class);
        MensajeNotificacion m = new MensajeNotificacion(negocio, turno, "a@b.c", TipoNotificacion.RECORDATORIO_48HS,
                "s", "c", new java.util.ArrayList<>(acciones()));
        assertThatThrownBy(() -> m.acciones().add(null)).isInstanceOf(UnsupportedOperationException.class);
        assertThat(UUID.fromString(turno.getId().toString())).isEqualTo(turno.getId());
    }
}
