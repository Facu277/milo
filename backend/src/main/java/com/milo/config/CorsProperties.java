package com.milo.config;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades {@code milo.cors.*}. {@code allowed-origins} admite una lista separada por
 * comas (variable {@code CORS_ALLOWED_ORIGINS}); por defecto el Vite dev server.
 */
@Validated
@ConfigurationProperties(prefix = "milo.cors")
public record CorsProperties(@NotEmpty List<String> allowedOrigins) {
}
