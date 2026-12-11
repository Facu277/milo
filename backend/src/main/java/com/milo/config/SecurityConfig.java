package com.milo.config;

import com.milo.config.security.JwtAuthenticationFilter;
import com.milo.config.security.JwtService;
import com.milo.config.security.RestAccessDeniedHandler;
import com.milo.config.security.RestAuthenticationEntryPoint;
import com.milo.service.AuthService;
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

/**
 * Seguridad stateless con JWT.
 *
 * <ul>
 *   <li>Sin sesión HTTP, sin CSRF (API con Bearer token), sin form login ni HTTP Basic.</li>
 *   <li>CORS desde {@code milo.cors.allowed-origins}.</li>
 *   <li>Públicos: login, registro de cliente y portal público ({@code GET /api/v1/publico/**}).
 *       Todo lo demás exige autenticación; la autorización fina por rol se hace con
 *       {@code @PreAuthorize} en los controllers ({@link EnableMethodSecurity}).</li>
 *   <li>401/403 en {@code ProblemDetail} vía {@link RestAuthenticationEntryPoint} y
 *       {@link RestAccessDeniedHandler}.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    public static final String[] ENDPOINTS_PUBLICOS_POST = {
            "/api/v1/auth/login",
            "/api/v1/auth/registro-cliente"
    };

    public static final String[] ENDPOINTS_PUBLICOS_GET = {
            "/api/v1/publico/**"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            JwtService jwtService,
            AuthService authService,
            CorsConfigurationSource corsConfigurationSource,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler) throws Exception {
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
                        .anyRequest().authenticated())
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, authService),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
