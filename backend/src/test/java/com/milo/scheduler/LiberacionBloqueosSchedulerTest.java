package com.milo.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.milo.service.TurnoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;

@ExtendWith(MockitoExtension.class)
class LiberacionBloqueosSchedulerTest {

    @Mock private TurnoService turnoService;

    @Test
    void delegaEnElServicio() {
        when(turnoService.liberarBloqueosVencidos()).thenReturn(3);

        new LiberacionBloqueosScheduler(turnoService).liberarBloqueosVencidos();

        verify(turnoService).liberarBloqueosVencidos();
    }

    @Test
    void sinVencidosTambienDelega() {
        when(turnoService.liberarBloqueosVencidos()).thenReturn(0);

        new LiberacionBloqueosScheduler(turnoService).liberarBloqueosVencidos();

        verify(turnoService).liberarBloqueosVencidos();
    }

    @Test
    void unErrorNoDetieneElScheduler() {
        when(turnoService.liberarBloqueosVencidos()).thenThrow(new IllegalStateException("BD caída"));

        assertThatCode(() -> new LiberacionBloqueosScheduler(turnoService).liberarBloqueosVencidos())
                .doesNotThrowAnyException();
    }

    @Test
    void correCada60Segundos() throws NoSuchMethodException {
        Scheduled s = LiberacionBloqueosScheduler.class.getMethod("liberarBloqueosVencidos")
                .getAnnotation(Scheduled.class);
        assertThat(s).isNotNull();
        assertThat(s.fixedRate()).isEqualTo(60000L);
    }
}
