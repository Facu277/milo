package com.milo.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.milo.MiloApplication;
import java.io.InputStream;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.mock.env.MockEnvironment;

@DisplayName("GuardiaArranque (fail-closed de configuración)")
class GuardiaArranqueTest {

    private static final String SECRETO_PROPIO = "Zq8w3J1nV0pR6sT2uX9yB4cD7eF5gH1kL3mN8oP0qR2s";
    private static final String PLACEHOLDER_JWT = "reemplazar_por_un_secreto_largo_y_aleatorio";
    private static final String CON_SEED = "classpath:db/migration,classpath:db/seed-dev";

    private static MockEnvironment entorno(String... perfiles) {
        MockEnvironment env = vacio(perfiles);
        env.setProperty("spring.flyway.locations", "classpath:db/migration");
        env.setProperty("milo.jwt.secret", SECRETO_PROPIO);
        env.setProperty("spring.datasource.password", "una-clave-de-bd-propia");
        return env;
    }

    private static MockEnvironment vacio(String... perfiles) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(perfiles);
        return env;
    }

    @Nested
    @DisplayName("seed demo (N1)")
    class SeedDemo {

        @Test
        void sinPerfilYConSeedEnLasLocationsAbortaConMensajeClaro() {
            MockEnvironment env = entorno();
            env.setProperty("spring.flyway.locations", CON_SEED);

            assertThatThrownBy(() -> GuardiaArranque.validar(env))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("db/seed-dev")
                    .hasMessageContaining("SPRING_PROFILES_ACTIVE");
        }

        @Test
        void conPerfilProdYSeedAborta() {
            MockEnvironment env = entorno("prod");
            env.setProperty("spring.flyway.locations", CON_SEED);

            assertThat(GuardiaArranque.problemas(env)).singleElement().asString().contains("[prod]");
        }

        @Test
        void detectaElSeedEnFormatoIndexado() {
            MockEnvironment env = vacio("prod");
            env.withProperty("spring.flyway.locations[0]", "classpath:db/migration")
                    .withProperty("spring.flyway.locations[1]", "filesystem:src/main/resources/db/seed-dev");

            assertThat(GuardiaArranque.problemas(env)).hasSize(1);
        }

        @ParameterizedTest
        @ValueSource(strings = {"dev", "test"})
        void conPerfilDevOTestElSeedEstaPermitido(String perfil) {
            MockEnvironment env = entorno(perfil);
            env.setProperty("spring.flyway.locations", CON_SEED);

            assertThat(GuardiaArranque.problemas(env)).isEmpty();
        }

        @Test
        void conFlywayDeshabilitadoNoImporta() {
            MockEnvironment env = entorno("prod");
            env.setProperty("spring.flyway.locations", CON_SEED);
            env.setProperty("spring.flyway.enabled", "false");

            assertThat(GuardiaArranque.problemas(env)).isEmpty();
        }

        @Test
        void sinPerfilYSoloEsquemaArranca() {
            assertThatCode(() -> GuardiaArranque.validar(entorno())).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("secretos de ejemplo (N7)")
    class Secretos {

        @ParameterizedTest
        @ValueSource(strings = {"dev", "prod", ""})
        void rechazaElPlaceholderDeJwtSecretFueraDeTest(String perfil) {
            MockEnvironment env = perfil.isEmpty() ? entorno() : entorno(perfil);
            env.setProperty("milo.jwt.secret", PLACEHOLDER_JWT);

            assertThatThrownBy(() -> GuardiaArranque.validar(env))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("JWT_SECRET")
                    .hasMessageContaining("openssl rand")
                    // Nunca se imprime el valor del secreto.
                    .message().doesNotContain(PLACEHOLDER_JWT);
        }

        @ParameterizedTest
        @ValueSource(strings = {"changeme", "  SECRET ", "cambiar_esto", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
        void rechazaSecretosJwtObvios(String secreto) {
            MockEnvironment env = entorno("prod");
            env.setProperty("milo.jwt.secret", secreto);

            assertThat(GuardiaArranque.problemas(env)).singleElement().asString().contains("JWT_SECRET");
        }

        @Test
        void enElPerfilTestNoSeValidaElSecreto() {
            MockEnvironment env = entorno("test");
            env.setProperty("milo.jwt.secret", PLACEHOLDER_JWT);

            assertThat(GuardiaArranque.problemas(env)).isEmpty();
        }

        @Test
        void jwtSecretAusenteOConPlaceholderSinResolverLoInformaLaValidacionDePropiedades() {
            MockEnvironment sinSecreto = vacio("prod");
            MockEnvironment sinResolver = vacio("prod");
            sinResolver.setProperty("milo.jwt.secret", "${VARIABLE_QUE_NO_EXISTE}");

            assertThat(GuardiaArranque.problemas(sinSecreto)).isEmpty();
            assertThat(GuardiaArranque.problemas(sinResolver)).isEmpty();
        }

        @Test
        void rechazaLaPasswordDeBdDeEjemploEnProd() {
            MockEnvironment env = entorno("prod");
            env.setProperty("spring.datasource.password", "cambiar_esto");

            assertThatThrownBy(() -> GuardiaArranque.validar(env))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("DB_PASSWORD");
        }

        @ParameterizedTest
        @ValueSource(strings = {"dev", "test"})
        void laPasswordDeBdDeEjemploSeToleraEnDevYTest(String perfil) {
            MockEnvironment env = entorno(perfil);
            env.setProperty("spring.datasource.password", "cambiar_esto");

            assertThat(GuardiaArranque.problemas(env)).isEmpty();
        }

        @Test
        void informaTodosLosProblemasJuntos() {
            MockEnvironment env = entorno();
            env.setProperty("spring.flyway.locations", CON_SEED);
            env.setProperty("milo.jwt.secret", PLACEHOLDER_JWT);
            env.setProperty("spring.datasource.password", "cambiar_esto");

            assertThat(GuardiaArranque.problemas(env)).hasSize(3);
        }

        @Test
        void losPlaceholdersDeEnvExampleEstanEnLasListas() throws Exception {
            Properties ejemplo = new Properties();
            try (InputStream in = new java.io.FileInputStream("../.env.example")) {
                ejemplo.load(in);
            }
            assertThat(GuardiaArranque.esObvio(ejemplo.getProperty("JWT_SECRET"), GuardiaArranque.SECRETOS_JWT_OBVIOS))
                    .isTrue();
            assertThat(GuardiaArranque.esObvio(ejemplo.getProperty("DB_PASSWORD"),
                    GuardiaArranque.PASSWORDS_BD_OBVIAS)).isTrue();
        }
    }

    @Nested
    @DisplayName("registro en spring.factories")
    class Registro {

        /**
         * Arranque real de SpringApplication (sin web ni BD): el initializer corre antes de crear
         * los beans, así que aborta sin llegar a conectarse a PostgreSQL ni a migrar.
         */
        @Test
        void abortaElArranqueRealAntesDeCrearBeans() {
            SpringApplicationBuilder app = new SpringApplicationBuilder(MiloApplication.class)
                    .web(WebApplicationType.NONE)
                    .logStartupInfo(false);

            assertThatThrownBy(() -> app.run("--spring.profiles.active=prod",
                    "--spring.flyway.locations=" + CON_SEED,
                    "--milo.jwt.secret=" + SECRETO_PROPIO,
                    "--spring.datasource.password=una-clave-de-bd-propia",
                    "--spring.main.banner-mode=off"))
                    .hasStackTraceContaining("Configuración insegura")
                    .hasStackTraceContaining("db/seed-dev");
        }
    }
}
