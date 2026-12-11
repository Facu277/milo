package com.milo.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.milo.dto.notificacion.RecordatorioSimulacionResponse;
import com.milo.service.Recordatorio48HsService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;

@ExtendWith(MockitoExtension.class)
class Recordatorio48HsSchedulerTest {

    @Mock private Recordatorio48HsService recordatorioService;

    @Test
    void delegaEnLaPasadaGlobalDelServicio() {
        when(recordatorioService.procesarVentana())
                .thenReturn(new RecordatorioSimulacionResponse(null, null, 0, 0, 0, List.of()));

        new Recordatorio48HsScheduler(recordatorioService).enviarRecordatorios();

        verify(recordatorioService).procesarVentana();
    }

    @Test
    void unErrorNoDetieneElScheduler() {
        when(recordatorioService.procesarVentana()).thenThrow(new IllegalStateException("x"));

        assertThatCode(() -> new Recordatorio48HsScheduler(recordatorioService).enviarRecordatorios())
                .doesNotThrowAnyException();
    }

    @Test
    void correCadaHoraEnPuntoEnHoraArgentina() throws NoSuchMethodException {
        Scheduled s = Recordatorio48HsScheduler.class.getMethod("enviarRecordatorios").getAnnotation(Scheduled.class);
        assertThat(s.cron()).isEqualTo("0 0 * * * *");
        assertThat(s.zone()).isEqualTo("America/Argentina/Buenos_Aires");
    }
}
