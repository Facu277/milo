package com.milo.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades {@code milo.jwt.*}. El secreto viene de la variable de entorno
 * {@code JWT_SECRET} (nunca hardcodeado) y debe tener al menos 256 bits (HS256).
 *
 * @param secret            clave HMAC (mínimo 32 bytes en UTF-8)
 * @param expirationMinutes vigencia del token en minutos
 * @param issuer            emisor ({@code iss}) que se firma y se exige al validar
 */
@Validated
@ConfigurationProperties(prefix = "milo.jwt")
public record JwtProperties(
        @NotBlank String secret,
        @Positive long expirationMinutes,
        @DefaultValue("milo") @NotBlank String issuer) {

    public Duration expiracion() {
        return Duration.ofMinutes(expirationMinutes);
    }

    @Override
    public String toString() {
        // Nunca loguear el secreto.
        return "JwtProperties[secret=***, expirationMinutes=" + expirationMinutes + ", issuer=" + issuer + "]";
    }
}
