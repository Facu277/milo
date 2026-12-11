package com.milo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/**
 * La autenticación es propia (JWT + {@code AuthService}); se excluye el usuario en memoria
 * que Spring Boot crea por defecto (y su contraseña generada en el log).
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class MiloApplication {

    public static void main(String[] args) {
        SpringApplication.run(MiloApplication.class, args);
    }
}
