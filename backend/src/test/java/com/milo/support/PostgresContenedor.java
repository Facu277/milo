package com.milo.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * PostgreSQL 19 efímero (Testcontainers) compartido por TODOS los tests de integración de la
 * JVM (patrón singleton): se arranca una sola vez, en un puerto aleatorio, y Ryuk lo elimina al
 * terminar. Flyway aplica las migraciones reales (db/migration + db/seed-dev, perfil test) al levantar el primer contexto.
 *
 * <p>No se usa {@code @Container}: su ciclo de vida por clase detendría el contenedor mientras
 * el contexto de Spring cacheado todavía lo referencia.
 */
public final class PostgresContenedor {

    public static final DockerImageName IMAGEN = DockerImageName.parse("postgres:19-alpine");

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(IMAGEN)
            .withDatabaseName("milo_it")
            .withUsername("milo_it")
            .withPassword("milo_it");

    static {
        POSTGRES.start();
    }

    private PostgresContenedor() {
    }

    public static PostgreSQLContainer instancia() {
        return POSTGRES;
    }

    /** Propiedades del datasource (máxima precedencia: pisan application.yml y el .env local). */
    public static void registrar(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
