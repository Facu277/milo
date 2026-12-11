package com.milo.config;

import com.milo.config.security.JwtAuthenticationFilter;
import com.milo.config.security.JwtService;
import com.milo.config.security.LimiteIntentosFilter;
import com.milo.config.security.RestAccessDeniedHandler;
import com.milo.config.security.RestAuthenticationEntryPoint;
import com.milo.service.AuthService;
import java.time.Clock;
import java.util.Set;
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
 *   <li>Los POST públicos pasan por {@link LimiteIntentosFilter} (429 al superar
 *       {@code milo.seguridad.limite-intentos}).</li>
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

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            JwtService jwtService,
            AuthService authService,
            CorsConfigurationSource corsConfigurationSource,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            LimiteIntentosProperties limiteIntentosProperties,
            Clock clock,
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
                .addFilterBefore(new LimiteIntentosFilter(Set.of(ENDPOINTS_PUBLICOS_POST), limiteIntentosProperties,
                        clock, resolver), JwtAuthenticationFilter.class);
        return http.build();
    }
}
