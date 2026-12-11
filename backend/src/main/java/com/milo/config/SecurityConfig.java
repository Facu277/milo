package com.milo.config;

import com.milo.config.security.JwtAuthenticationFilter;
import com.milo.config.security.JwtService;
import com.milo.config.security.LimiteIntentosFilter;
import com.milo.config.security.LimiteIntentosFilter.Alcance;
import com.milo.config.security.LimiteIntentosFilter.Regla;
import com.milo.config.security.LimitesDeIntentos;
import com.milo.config.security.RestAccessDeniedHandler;
import com.milo.config.security.RestAuthenticationEntryPoint;
import com.milo.service.AuthService;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Seguridad stateless con JWT.
 *
 * <ul>
 *   <li>Sin sesión HTTP, sin CSRF (API con Bearer token), sin form login ni HTTP Basic.</li>
 *   <li>CORS desde {@code milo.cors.allowed-origins}.</li>
 *   <li>Públicos: login, registro de cliente, registro de negocio y portal público
 *       (rutas GET explícitas de {@code /api/v1/publico}). Todo lo demás exige autenticación.</li>
 *   <li>Límites de intentos ({@link LimiteIntentosFilter}, 429 al superar
 *       {@code milo.seguridad.limite-intentos}): los POST públicos por IP (antes del filtro JWT) y
 *       las operaciones que permiten enumerar cuentas o adivinar la contraseña actual por usuario
 *       autenticado ({@link #OPERACIONES_LIMITADAS_POR_USUARIO}, después del filtro JWT). El match
 *       es sobre el path decodificado y normalizado, igual que las reglas de este archivo.</li>
 *   <li>Autorización en dos niveles: reglas gruesas por prefijo de URL acá
 *       ({@code /owner/**}, {@code /admin/**}, {@code /empleado/**}, {@code /clientes/me/**},
 *       {@code /pagos/**}) y {@code @PreAuthorize}
 *       por rol en cada controller ({@link EnableMethodSecurity}).</li>
 *   <li>Solo se activa en aplicaciones web servlet: los handlers 401/403 dependen del
 *       {@code HandlerExceptionResolver} de Spring MVC, que no existe con
 *       {@code spring.main.web-application-type=none} (p. ej. tareas batch o tests sin web).</li>
 *   <li>401/403 en {@code ProblemDetail} vía {@link RestAuthenticationEntryPoint} y
 *       {@link RestAccessDeniedHandler}.</li>
 * </ul>
 */
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    public static final String[] ENDPOINTS_PUBLICOS_POST = {
            "/api/v1/auth/login",
            "/api/v1/auth/registro-cliente",
            "/api/v1/publico/registro-negocio"
    };

    /** Rutas explícitas: un endpoint nuevo bajo /publico no queda abierto por accidente. */
    public static final String[] ENDPOINTS_PUBLICOS_GET = {
            "/api/v1/publico/negocios",
            "/api/v1/publico/negocios/{negocioId}",
            "/api/v1/publico/negocios/{negocioId}/servicios",
            "/api/v1/publico/negocios/{negocioId}/servicios/{servicioId}/empleados",
            "/api/v1/publico/negocios/{negocioId}/servicios/{servicioId}/disponibilidad"
    };

    /**
     * Operaciones autenticadas limitadas por usuario ({@code sub}): el 409 de "email ya registrado"
     * permite enumerar cuentas (rectificación ARCO del email, alta de empleado) y la rectificación
     * del email y la supresión verifican la contraseña actual (adivinación con un JWT robado).
     */
    public static final List<Regla> OPERACIONES_LIMITADAS_POR_USUARIO = List.of(
            new Regla(HttpMethod.PATCH, "/api/v1/clientes/me/privacidad/rectificar"),
            new Regla(HttpMethod.DELETE, "/api/v1/clientes/me/privacidad/suprimir"),
            new Regla(HttpMethod.POST, "/api/v1/admin/empleados"));

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            JwtService jwtService,
            AuthService authService,
            CorsConfigurationSource corsConfigurationSource,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            LimitesDeIntentos limitesDeIntentos,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) throws Exception {
        JwtAuthenticationFilter jwtFilter = new JwtAuthenticationFilter(jwtService, authService);
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, ENDPOINTS_PUBLICOS_POST).permitAll()
                        .requestMatchers(HttpMethod.GET, ENDPOINTS_PUBLICOS_GET).permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/v1/owner/**").hasRole("OWNER")
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        // El ADMIN también puede prestar servicios y tener agenda propia (docs/01 §2.2).
                        .requestMatchers("/api/v1/empleado/**").hasAnyRole("EMPLEADO", "ADMIN")
                        .requestMatchers("/api/v1/clientes/me/**").hasRole("CLIENTE")
                        .requestMatchers("/api/v1/pagos/**").hasRole("CLIENTE")
                        .requestMatchers("/api/v1/notificaciones-simuladas/**")
                        .hasAnyRole("CLIENTE", "ADMIN", "OWNER")
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new LimiteIntentosFilter(Alcance.IP, reglasPublicasPost(), limitesDeIntentos.porIp(),
                        resolver), JwtAuthenticationFilter.class)
                .addFilterAfter(new LimiteIntentosFilter(Alcance.USUARIO, OPERACIONES_LIMITADAS_POR_USUARIO,
                        limitesDeIntentos.porUsuario(), resolver), JwtAuthenticationFilter.class);
        return http.build();
    }

    private static List<Regla> reglasPublicasPost() {
        return Arrays.stream(ENDPOINTS_PUBLICOS_POST).map(ruta -> new Regla(HttpMethod.POST, ruta)).toList();
    }
}
