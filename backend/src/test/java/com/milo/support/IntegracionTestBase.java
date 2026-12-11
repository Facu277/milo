package com.milo.support;

import com.milo.config.ClockConfig;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.enums.RolSistema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base de los tests de integración: contexto Spring completo (perfil {@code test}) contra el
 * PostgreSQL 19 de {@link PostgresContenedor}, con Flyway real (esquema + seed docs/05), MockMvc y los schedulers
 * desactivados ({@code milo.scheduling.enabled=false}).
 *
 * <p>Todas las subclases comparten la MISMA configuración, así Spring cachea un único contexto
 * para toda la suite (no agregar {@code @MockitoBean} ni propiedades propias en las subclases).
 *
 * <p>Aislamiento de datos: las clases que no necesitan confirmar transacciones se anotan con
 * {@code @Transactional} (rollback al final de cada test). Las que sí (concurrencia, recordatorio
 * con {@code REQUIRES_NEW}) limpian explícitamente lo que crean, para que el seed quede intacto.
 */
@SpringBootTest(properties = "milo.scheduling.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegracionTestBase {

    @Autowired
    protected JdbcTemplate jdbc;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresContenedor.registrar(registry);
    }

    @AfterEach
    void limpiarContextoDeSeguridad() {
        SecurityContextHolder.clearContext();
    }

    // ------------------------------------------------------------------
    // Usuario autenticado para invocar servicios directamente (sin HTTP)
    // ------------------------------------------------------------------

    protected static void autenticarComo(UsuarioAutenticado usuario) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(usuario, null,
                usuario.authorities()));
        SecurityContextHolder.setContext(context);
    }

    protected static UsuarioAutenticado cliente(UUID id, String email) {
        return new UsuarioAutenticado(id, email, RolSistema.CLIENTE, null);
    }

    // ------------------------------------------------------------------
    // Tiempo (hora local de Argentina, igual que el Clock de la aplicación)
    // ------------------------------------------------------------------

    protected static LocalDate hoy() {
        return LocalDate.now(ClockConfig.ZONA_ARGENTINA);
    }

    protected static LocalDateTime ahoraLocal() {
        return LocalDateTime.now(ClockConfig.ZONA_ARGENTINA);
    }
}
