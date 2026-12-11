package com.milo.config;

import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades {@code milo.seguridad.limite-intentos.*}: freno a fuerza bruta y enumeración en
 * login y registros públicos.
 *
 * @param maximo         requests permitidas por IP y endpoint dentro de cada ventana
 * @param ventanaSegundos duración de la ventana fija
 */
@Validated
@ConfigurationProperties(prefix = "milo.seguridad.limite-intentos")
public record LimiteIntentosProperties(
        @DefaultValue("10") @Positive int maximo,
        @DefaultValue("60") @Positive int ventanaSegundos) {

    public Duration ventana() {
        return Duration.ofSeconds(ventanaSegundos);
    }
}
