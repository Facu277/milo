package com.milo.config;

import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades {@code milo.seguridad.limite-intentos.*}: freno a fuerza bruta y enumeración de
 * cuentas. Todas las ventanas son fijas y de la misma duración.
 *
 * @param maximo                 requests por IP (IPv6 agrupada por /64) y endpoint público (login,
 *                               registros) dentro de cada ventana
 * @param ventanaSegundos        duración de la ventana fija
 * @param maximoFallidosPorEmail logins fallidos por email (aunque la cuenta no exista) antes de
 *                               responder 429 a ese email durante el resto de la ventana
 * @param maximoPorUsuario       operaciones sensibles por usuario autenticado ({@code sub} del JWT):
 *                               rectificación y supresión ARCO, alta de empleado
 * @param maxClaves              tope de claves en memoria de cada limitador (evicción de la más antigua)
 */
@Validated
@ConfigurationProperties(prefix = "milo.seguridad.limite-intentos")
public record LimiteIntentosProperties(
        @DefaultValue("10") @Positive int maximo,
        @DefaultValue("60") @Positive int ventanaSegundos,
        @DefaultValue("5") @Positive int maximoFallidosPorEmail,
        @DefaultValue("10") @Positive int maximoPorUsuario,
        @DefaultValue("10000") @Positive int maxClaves) {

    public Duration ventana() {
        return Duration.ofSeconds(ventanaSegundos);
    }
}
