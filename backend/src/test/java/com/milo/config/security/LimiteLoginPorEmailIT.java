package com.milo.config.security;

import static com.milo.support.SeedIds.*;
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
 * Límite de logins fallidos POR EMAIL, end-to-end (Tomcat real + AuthService + LimitesDeIntentos).
 * Contexto propio: el límite por IP es alto (todas las requests salen de 127.0.0.1 y no debe tapar
 * el límite por email) y el de fallidos por email es 2. Cada test usa un email distinto porque el
 * contador vive en memoria durante todo el contexto. Solo hace logins: no modifica el seed.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "milo.scheduling.enabled=false",
        "milo.seguridad.limite-intentos.maximo=1000",
        "milo.seguridad.limite-intentos.maximo-fallidos-por-email=2",
        "milo.seguridad.limite-intentos.ventana-segundos=60"})
@ActiveProfiles("test")
@DisplayName("Límite de logins fallidos por email en la cadena HTTP real (429)")
class LimiteLoginPorEmailIT {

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
    void tras2FallidosElEmailResponde429AunqueLaPasswordSeaCorrecta() throws Exception {
        for (int i = 0; i < 2; i++) {
            assertThat(login(EMAIL_JUAN, "incorrecta").statusCode()).isEqualTo(401);
        }

        HttpResponse<String> bloqueada = login(EMAIL_JUAN, PASSWORD_CLIENTE);

        assertThat(bloqueada.statusCode()).isEqualTo(429);
        assertThat(bloqueada.headers().firstValue("Content-Type"))
                .hasValueSatisfying(ct -> assertThat(ct).startsWith("application/problem+json"));
        assertThat(bloqueada.headers().firstValue("Retry-After")).hasValueSatisfying(
                s -> assertThat(Long.parseLong(s)).isBetween(1L, 60L));
        JsonNode cuerpo = objectMapper.readTree(bloqueada.body());
        assertThat(cuerpo.get("codigo").asString()).isEqualTo("DEMASIADOS_INTENTOS");
        assertThat(cuerpo.has("token")).isFalse();
    }

    @Test
    void elBloqueoDeUnEmailNoAfectaAOtroEmailDesdeLaMismaIp() throws Exception {
        for (int i = 0; i < 2; i++) {
            assertThat(login(EMAIL_FLOR, "incorrecta").statusCode()).isEqualTo(401);
        }
        assertThat(login(EMAIL_FLOR, PASSWORD_CLIENTE).statusCode()).isEqualTo(429);

        HttpResponse<String> otro = login(EMAIL_DIEGO, PASSWORD_ADMIN);

        assertThat(otro.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(otro.body()).get("token").asString()).isNotBlank();
    }

    @Test
    void lasVariantesDeMayusculasYEspaciosDelEmailCompartenContador() throws Exception {
        assertThat(login(EMAIL_SOFIA.toUpperCase(), "incorrecta").statusCode()).isEqualTo(401);
        assertThat(login("  " + EMAIL_SOFIA + "  ", "incorrecta").statusCode()).isEqualTo(401);

        assertThat(login(EMAIL_SOFIA, PASSWORD_EMPLEADO).statusCode()).isEqualTo(429);
    }

    @Test
    void unEmailInexistenteTambienSeBloqueaParaNoRevelarQueNoExiste() throws Exception {
        String inexistente = "nadie-limite-email@ejemplo.com";
        for (int i = 0; i < 2; i++) {
            assertThat(login(inexistente, "incorrecta").statusCode()).isEqualTo(401);
        }

        assertThat(login(inexistente, "incorrecta").statusCode()).isEqualTo(429);
    }

    @Test
    void unLoginExitosoReiniciaElContadorDelEmail() throws Exception {
        assertThat(login(EMAIL_LUCIA, "incorrecta").statusCode()).isEqualTo(401);
        assertThat(login(EMAIL_LUCIA, PASSWORD_ADMIN).statusCode()).isEqualTo(200);

        // Sin el reinicio, este sería el segundo fallido y el siguiente intento daría 429.
        assertThat(login(EMAIL_LUCIA, "incorrecta").statusCode()).isEqualTo(401);
        assertThat(login(EMAIL_LUCIA, PASSWORD_ADMIN).statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> login(String email, String password) throws Exception {
        String json = objectMapper.writeValueAsString(java.util.Map.of("email", email, "password", password));
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
