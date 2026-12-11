package com.milo.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Habilita los schedulers ({@code com.milo.scheduler}). Se desactivan con
 * {@code milo.scheduling.enabled=false} (p. ej. en tests de integración o pruebas manuales).
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(prefix = "milo.scheduling", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {

    public static final String PROPIEDAD_HABILITADO = "milo.scheduling.enabled";
}
