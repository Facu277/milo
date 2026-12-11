package com.milo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * {@link PasswordEncoder} BCrypt (cost 10, compatible con los hashes {@code $2a$} del seed dev V2).
 * Vive separado de {@code SecurityConfig} para evitar un ciclo de beans
 * (SecurityConfig → filtro JWT → AuthService → PasswordEncoder).
 */
@Configuration(proxyBeanMethods = false)
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
