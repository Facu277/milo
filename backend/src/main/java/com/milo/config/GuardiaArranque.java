package com.milo.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Validaciones fail-closed de configuración, antes de crear cualquier bean (Flyway incluido).
 * Registrado en {@code META-INF/spring.factories}, así aplica a {@code mvn spring-boot:run}, al jar
 * y a los tests de integración. Si algo falla, la aplicación NO arranca y el mensaje dice cómo
 * corregirlo (sin imprimir nunca el valor de un secreto).
 *
 * <ol>
 *   <li><b>Seed demo fuera de dev/test:</b> si {@code spring.flyway.locations} incluye
 *       {@code db/seed-dev} (cuentas demo con contraseñas públicas de docs/05) y no está activo el
 *       perfil {@code dev} ni {@code test}, aborta. Cubre un perfil olvidado u otro perfil que
 *       herede por error las locations del seed.</li>
 *   <li><b>JWT_SECRET de ejemplo:</b> fuera del perfil {@code test} rechaza el placeholder de
 *       {@code .env.example} y valores obvios ({@link #SECRETOS_JWT_OBVIOS}, un solo carácter
 *       repetido): con un secreto público cualquiera podría firmar tokens de OWNER.</li>
 *   <li><b>Contraseña de BD de ejemplo:</b> fuera de {@code dev} y {@code test} rechaza
 *       {@code cambiar_esto} y valores obvios. En {@code dev} se tolera porque la base de
 *       docker-compose solo escucha en 127.0.0.1.</li>
 * </ol>
 */
public class GuardiaArranque implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    static final String PERFIL_DEV = "dev";
    static final String PERFIL_TEST = "test";
    static final String UBICACION_SEED = "db/seed-dev";

    /** Placeholder exacto de {@code .env.example} y valores triviales (comparación sin mayúsculas). */
    static final Set<String> SECRETOS_JWT_OBVIOS = Set.of(
            "reemplazar_por_un_secreto_largo_y_aleatorio",
            "cambiar_esto", "changeme", "change_me", "change-me", "secret", "secreto", "jwt_secret", "jwtsecret",
            "password", "milo", "test", "dev");

    /** Placeholder de {@code DB_PASSWORD} / {@code POSTGRES_PASSWORD} en {@code .env.example} y triviales. */
    static final Set<String> PASSWORDS_BD_OBVIAS = Set.of(
            "cambiar_esto", "changeme", "change_me", "postgres", "password", "milo", "admin", "123456");

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        validar(context.getEnvironment());
    }

    /** @throws IllegalStateException con todos los problemas encontrados */
    public static void validar(ConfigurableEnvironment env) {
        List<String> problemas = problemas(env);
        if (!problemas.isEmpty()) {
            throw new IllegalStateException("Configuración insegura, Milo no arranca:\n - "
                    + String.join("\n - ", problemas));
        }
    }

    static List<String> problemas(ConfigurableEnvironment env) {
        Set<String> perfiles = Set.copyOf(Arrays.asList(env.getActiveProfiles()));
        boolean dev = perfiles.contains(PERFIL_DEV);
        boolean test = perfiles.contains(PERFIL_TEST);
        List<String> problemas = new ArrayList<>();

        if (!dev && !test && flywayHabilitado(env) && incluyeSeedDemo(env)) {
            problemas.add("spring.flyway.locations incluye " + UBICACION_SEED + " (datos y cuentas demo de docs/05) "
                    + "pero el perfil activo es " + perfiles + ". El seed solo se permite con el perfil 'dev' o "
                    + "'test'. Activá un perfil explícito (SPRING_PROFILES_ACTIVE=dev para desarrollo local, "
                    + "=prod para producción) y no agregues " + UBICACION_SEED + " a las locations de otros perfiles.");
        }
        if (!test && esObvio(propiedad(env, "milo.jwt.secret"), SECRETOS_JWT_OBVIOS)) {
            problemas.add("JWT_SECRET (milo.jwt.secret) es el valor de ejemplo de .env.example o uno trivial. "
                    + "Generá uno propio de al menos 32 bytes aleatorios, p. ej. `openssl rand -base64 48`, "
                    + "y definilo en .env o como variable de entorno.");
        }
        if (!dev && !test && esObvio(propiedad(env, "spring.datasource.password"), PASSWORDS_BD_OBVIAS)) {
            problemas.add("DB_PASSWORD (spring.datasource.password) es el valor de ejemplo de .env.example "
                    + "('cambiar_esto') o uno trivial. Fuera del perfil dev usá una contraseña propia.");
        }
        return problemas;
    }

    private static boolean flywayHabilitado(ConfigurableEnvironment env) {
        return !"false".equalsIgnoreCase(propiedad(env, "spring.flyway.enabled"));
    }

    private static boolean incluyeSeedDemo(ConfigurableEnvironment env) {
        List<String> ubicaciones;
        try {
            ubicaciones = Binder.get(env).bind("spring.flyway.locations", Bindable.listOf(String.class))
                    .orElse(List.of());
        } catch (RuntimeException ex) {
            String crudo = propiedad(env, "spring.flyway.locations");
            ubicaciones = crudo == null ? List.of() : List.of(crudo.split(","));
        }
        return ubicaciones.stream()
                .map(u -> u.trim().replace('\\', '/'))
                .anyMatch(u -> u.contains(UBICACION_SEED));
    }

    /**
     * Valor resuelto, o {@code null} si no está o tiene un placeholder sin resolver (p. ej. falta
     * la variable de entorno: ese error lo informa después la validación de las propiedades).
     */
    private static String propiedad(ConfigurableEnvironment env, String clave) {
        try {
            return env.getProperty(clave);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    static boolean esObvio(String valor, Set<String> obvios) {
        if (valor == null || valor.isBlank()) {
            return false;
        }
        String normalizado = valor.trim().toLowerCase(Locale.ROOT);
        return obvios.contains(normalizado) || normalizado.chars().distinct().count() == 1;
    }
}
