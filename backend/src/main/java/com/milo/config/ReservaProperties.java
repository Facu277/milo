package com.milo.config;

import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades {@code milo.reserva.*} (docs/02 y docs/03).
 *
 * @param bloqueoMinutos              vigencia del bloqueo del slot en {@code PENDIENTE_PAGO}
 * @param politicaReprogramacionHoras anticipación mínima para reprogramar sin costo
 */
@Validated
@ConfigurationProperties(prefix = "milo.reserva")
public record ReservaProperties(
        @DefaultValue("15") @Positive int bloqueoMinutos,
        @DefaultValue("48") @Positive int politicaReprogramacionHoras) {

    public Duration bloqueo() {
        return Duration.ofMinutes(bloqueoMinutos);
    }

    public Duration politicaReprogramacion() {
        return Duration.ofHours(politicaReprogramacionHoras);
    }
}
