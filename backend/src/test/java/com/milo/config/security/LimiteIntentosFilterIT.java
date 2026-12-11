package com.milo.config.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.milo.support.PostgresContenedor;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * {@link LimiteIntentosFilter} cableado en la cadena de seguridad REAL, con Tomcat y tráfico HTTP
 * real: el 429 sale como ProblemDetail con {@code Retry-After}, y la ruta limitada no se puede
 * esquivar codificando caracteres de la URL. Contexto propio con un máximo bajo (2 por ventana).
 * Cada test usa un endpoint distinto porque el contador vive en memoria durante todo el contexto.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "milo.scheduling.enabled=false",
        "milo.seguridad.limite-intentos.maximo=2",
        "milo.seguridad.limite-intentos.ventana-segundos=60"})
@ActiveProfiles("test")
@DisplayName("LimiteIntentosFilter en la cadena HTTP real (429)")
class LimiteIntentosFilterIT {

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @LocalServerPort
    int puerto;

    @Autowired
    ObjectMapper objectMapper;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresContenedor.registrar(registry);
    }

    @Test
    void loginSuperadoElMaximoResponde429ProblemDetailConRetryAfter() throws Exception {
        String credencialesInvalidas = "{\"email\":\"nadie@ejemplo.com\",\"password\":\"incorrecta\"}";
        for (int i = 0; i < 2; i++) {
            assertThat(post("/api/v1/auth/login", credencialesInvalidas).statusCode()).isEqualTo(401);
        }

        HttpResponse<String> bloqueada = post("/api/v1/auth/login", credencialesInvalidas);

        assertThat(bloqueada.statusCode()).isEqualTo(429);
        assertThat(bloqueada.headers().firstValue("Content-Type"))
                .hasValueSatisfying(ct -> assertThat(ct).startsWith("application/problem+json"));
        assertThat(bloqueada.headers().firstValue("Retry-After")).hasValueSatisfying(
                s -> assertThat(Long.parseLong(s)).isBetween(1L, 60L));
        JsonNode cuerpo = objectMapper.readTree(bloqueada.body());
        assertThat(cuerpo.get("status").asInt()).isEqualTo(429);
        assertThat(cuerpo.get("codigo").asString()).isEqualTo("DEMASIADOS_INTENTOS");
    }

    @Test
    void codificarLaRutaNoEsquivaElLimite() throws Exception {
        for (int i = 0; i < 2; i++) {
            assertThat(post("/api/v1/auth/registro-cliente", "{}").statusCode()).isEqualTo(400);
        }

        // "%65" es una "e" codificada: si el contenedor la decodifica y la enruta al mismo
        // controlador, también tiene que contar para el límite (o ser rechazada), nunca pasar.
        HttpResponse<String> codificada = post("/api/v1/auth/registro-client%65", "{}");

        assertThat(codificada.statusCode())
                .as("la variante codificada de una ruta limitada no puede llegar al controlador (body: %s)",
                        codificada.body())
                .isNotEqualTo(400)
                .isIn(429, 401, 403, 404);
    }

    @Test
    void elPortalPublicoGetNoSeLimita() throws Exception {
        for (int i = 0; i < 5; i++) {
            HttpResponse<String> respuesta = HTTP.send(HttpRequest.newBuilder(uri("/api/v1/publico/negocios"))
                    .GET().build(), HttpResponse.BodyHandlers.ofString());
            assertThat(respuesta.statusCode()).isEqualTo(200);
        }
    }

    private HttpResponse<String> post(String ruta, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(ruta))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String ruta) {
        return URI.create("http://localhost:" + puerto + ruta);
    }
}
