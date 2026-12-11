package com.milo.scheduler;

import com.milo.service.TurnoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cada 60 s libera los turnos {@code PENDIENTE_PAGO} con el bloqueo de 15 min vencido
 * (docs/02 §2.4). Sin lógica propia: delega en {@link TurnoService#liberarBloqueosVencidos()}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "milo.scheduling", name = "enabled", havingValue = "true", matchIfMissing = true)
public class LiberacionBloqueosScheduler {

    private final TurnoService turnoService;

    @Scheduled(fixedRate = 60000)
    public void liberarBloqueosVencidos() {
        try {
            int liberados = turnoService.liberarBloqueosVencidos();
            if (liberados > 0) {
                log.info("LiberacionBloqueosScheduler: {} turnos liberados", liberados);
            }
        } catch (RuntimeException ex) {
            // No se propaga: el scheduler debe seguir corriendo en la próxima pasada.
            log.error("LiberacionBloqueosScheduler falló", ex);
        }
    }
}
