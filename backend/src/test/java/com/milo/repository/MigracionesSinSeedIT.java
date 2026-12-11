package com.milo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.milo.support.PostgresContenedor;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Producción: Flyway con SOLO {@code classpath:db/migration} (sin {@code db/seed-dev}) sobre un
 * PostgreSQL 19 limpio migra sin error y no deja datos demo ni credenciales de docs/05.
 *
 * <p>Sin contexto Spring: Flyway programático contra una base NUEVA creada en el contenedor
 * compartido de {@link PostgresContenedor} (no toca la base {@code milo_it} que usan el resto de
 * los IT con el seed). La base se elimina al terminar.
 */
@DisplayName("Flyway solo esquema (perfil prod): migra limpio y sin datos del seed")
class MigracionesSinSeedIT {

    private static final String BASE = "milo_sin_seed_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);

    private static PostgreSQLContainer postgres;
    private static String url;
    private static MigrateResult resultado;

    @BeforeAll
    static void migrarSoloEsquema() throws SQLException {
        postgres = PostgresContenedor.instancia();
        ejecutarEnBaseAdministrativa("CREATE DATABASE " + BASE);
        url = postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/" + BASE);

        resultado = Flyway.configure()
                .dataSource(url, postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .cleanDisabled(true)
                .load()
                .migrate();
    }

    @AfterAll
    static void eliminarBase() throws SQLException {
        ejecutarEnBaseAdministrativa("DROP DATABASE IF EXISTS " + BASE + " WITH (FORCE)");
    }

    @Test
    void migraSinErrorYSinVersionesDelSeed() {
        assertThat(resultado.success).isTrue();

        Flyway flyway = Flyway.configure()
                .dataSource(url, postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .load();
        List<String> aplicadas = new ArrayList<>();
        for (MigrationInfo info : flyway.info().applied()) {
            aplicadas.add(info.getVersion().getVersion());
        }
        // V2 (seed) y V3.1 (seed) viven en db/seed-dev: en producción no existen.
        assertThat(aplicadas).containsExactly("1", "3", "4");
        assertThat(flyway.info().pending()).isEmpty();
    }

    @Test
    void noHayDatosDemoEnLasTablasPrincipales() throws SQLException {
        for (String tabla : List.of("owners", "negocios", "usuarios_negocio", "clientes", "servicios",
                "agendas_empleado", "empleado_servicio", "turnos", "cliente_negocio")) {
            assertThat(contar("select count(*) from " + tabla)).as("filas en %s", tabla).isZero();
        }
    }

    @Test
    void existenTablaYColumnasAgregadasPorV3() throws SQLException {
        assertThat(contar("""
                select count(*) from information_schema.tables
                where table_schema = 'public' and table_name = 'empleado_servicio'
                """)).isEqualTo(1);
        assertThat(contar("""
                select count(*) from information_schema.columns
                where table_schema = 'public' and table_name = 'negocios' and column_name = 'cbu'
                """)).isEqualTo(1);
        // Consentimiento del negocio con NOT NULL aunque el backfill no haya tenido filas.
        assertThat(contar("""
                select count(*) from information_schema.columns
                where table_schema = 'public' and table_name = 'negocios'
                  and column_name in ('acepto_ley_25326', 'fecha_consentimiento') and is_nullable = 'NO'
                """)).isEqualTo(2);
    }

    private static long contar(String sql) throws SQLException {
        try (Connection c = DriverManager.getConnection(url, postgres.getUsername(), postgres.getPassword());
                Statement st = c.createStatement();
                ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    /** CREATE/DROP DATABASE no admiten transacción: se ejecutan en autocommit sobre la base del contenedor. */
    private static void ejecutarEnBaseAdministrativa(String ddl) throws SQLException {
        try (Connection c = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
                postgres.getPassword());
                Statement st = c.createStatement()) {
            c.setAutoCommit(true);
            st.execute(ddl);
        }
    }
}
