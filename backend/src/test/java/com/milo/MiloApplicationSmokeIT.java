package com.milo;

import static org.assertj.core.api.Assertions.assertThat;

import com.milo.config.SchedulingConfig;
import com.milo.support.PostgresContenedor;
import com.milo.support.SeedIds;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Smoke de arranque (equivalente a {@code mvn spring-boot:run}): contexto COMPLETO con Tomcat real
 * en un puerto aleatorio, Flyway (esquema + seed), {@code ddl-auto=validate} de Hibernate contra el esquema
 * migrado, cadena de seguridad JWT y tráfico HTTP real.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "milo.scheduling.enabled=false")
@ActiveProfiles("test")
@DisplayName("Smoke: la aplicación completa arranca contra PostgreSQL 19 (Testcontainers)")
class MiloApplicationSmokeIT {

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @LocalServerPort
    int puerto;

    @Autowired
    ApplicationContext contexto;

    @Autowired
    DataSource dataSource;

    @Autowired
    ObjectMapper objectMapper;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresContenedor.registrar(registry);
    }

    @Test
    void contextoArrancaEnPuertoAleatorioContraElContenedor() throws Exception {
        assertThat(puerto).isPositive().isNotEqualTo(8080);
        try (var conexion = dataSource.getConnection()) {
            assertThat(conexion.getMetaData().getURL()).isEqualTo(PostgresContenedor.instancia().getJdbcUrl());
            assertThat(conexion.getMetaData().getDatabaseProductVersion()).startsWith("19");
        }
        // Schedulers desactivados por milo.scheduling.enabled=false.
        assertThat(contexto.getBeanNamesForType(SchedulingConfig.class)).isEmpty();
    }

    @Test
    void portalPublicoRespondeConLosNegociosHabilitadosDelSeed() throws Exception {
        HttpResponse<String> respuesta = get("/api/v1/publico/negocios", null);

        assertThat(respuesta.statusCode()).isEqualTo(200);
        JsonNode negocios = objectMapper.readTree(respuesta.body());
        assertThat(negocios).hasSize(2);
        assertThat(negocios.toString()).contains("Estudio Estético Belgrano", "Barbería & Club Norte")
                .doesNotContain("Centro Kinésico Integral");
    }

    @Test
    void endpointProtegidoSinTokenResponde401ProblemDetail() throws Exception {
        HttpResponse<String> respuesta = get("/api/v1/owner/negocios", null);

        assertThat(respuesta.statusCode()).isEqualTo(401);
        assertThat(respuesta.headers().firstValue("Content-Type")).hasValueSatisfying(
                ct -> assertThat(ct).startsWith("application/problem+json"));
        assertThat(objectMapper.readTree(respuesta.body()).get("codigo").asString()).isEqualTo("NO_AUTENTICADO");
    }

    @Test
    void loginRealConCredencialDelSeedYUsoDelToken() throws Exception {
        HttpRequest login = HttpRequest.newBuilder(uri("/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"" + SeedIds.EMAIL_OWNER
                        + "\",\"password\":\"" + SeedIds.PASSWORD_OWNER + "\"}"))
                .build();
        HttpResponse<String> respuestaLogin = HTTP.send(login, HttpResponse.BodyHandlers.ofString());
        assertThat(respuestaLogin.statusCode()).isEqualTo(200);
        String token = objectMapper.readTree(respuestaLogin.body()).get("token").asString();

        HttpResponse<String> metricas = get("/api/v1/owner/metricas", token);

        assertThat(metricas.statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> get(String ruta, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(ruta)).GET();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String ruta) {
        return URI.create("http://localhost:" + puerto + ruta);
    }
}
