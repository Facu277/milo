package com.milo.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * {@link Clock} único de la aplicación. Los servicios y schedulers deben usar
 * {@code LocalDateTime.now(clock)} / {@code OffsetDateTime.now(clock)} en lugar de
 * {@code now()} directo, para que los tests puedan fijar el tiempo con
 * {@code Clock.fixed(...)}.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    public static final ZoneId ZONA_ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    @Bean
    public Clock clock() {
        return Clock.system(ZONA_ARGENTINA);
    }
}
