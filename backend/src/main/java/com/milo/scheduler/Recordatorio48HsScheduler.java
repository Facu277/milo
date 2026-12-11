package com.milo.scheduler;

import com.milo.service.Recordatorio48HsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cada hora en punto (hora de Argentina) genera el Email 2 para los turnos {@code CONFIRMADO}
 * que empiezan en {@code (now + 48 h, now + 49 h]} (docs/03 §3.2). Delega en
 * {@link Recordatorio48HsService#procesarVentana()}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "milo.scheduling", name = "enabled", havingValue = "true", matchIfMissing = true)
public class Recordatorio48HsScheduler {

    private final Recordatorio48HsService recordatorioService;

    @Scheduled(cron = "0 0 * * * *", zone = "America/Argentina/Buenos_Aires")
    public void enviarRecordatorios() {
        try {
            recordatorioService.procesarVentana();
        } catch (RuntimeException ex) {
            log.error("Recordatorio48HsScheduler falló", ex);
        }
    }
}
