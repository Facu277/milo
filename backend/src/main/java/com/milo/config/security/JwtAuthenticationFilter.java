package com.milo.config.security;

import com.milo.exception.MiloException;
import com.milo.service.AuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Autentica la request a partir del header {@code Authorization: Bearer <jwt>}.
 *
 * <p>Si el token es válido y la cuenta sigue vigente (usuario activo, negocio
 * HABILITADO, cliente no anonimizado) se carga {@link UsuarioAutenticado} en el
 * {@code SecurityContext}. Si no, la request sigue como anónima y el motivo queda en el
 * atributo {@link #ATRIBUTO_ERROR_AUTENTICACION}: los endpoints públicos siguen
 * funcionando y los protegidos responden 401/403 con ese motivo (ver
 * {@link RestAuthenticationEntryPoint}).
 *
 * <p>No se registra como {@code @Component} a propósito: Spring Boot lo agregaría también
 * como filtro de servlet global. Se instancia en {@code SecurityConfig}.
 */
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ATRIBUTO_ERROR_AUTENTICACION = JwtAuthenticationFilter.class.getName() + ".ERROR";
    private static final String PREFIJO_BEARER = "Bearer ";

    private final JwtService jwtService;
    private final AuthService authService;
    private final WebAuthenticationDetailsSource detailsSource = new WebAuthenticationDetailsSource();

    public JwtAuthenticationFilter(JwtService jwtService, AuthService authService) {
        this.jwtService = jwtService;
        this.authService = authService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, PREFIJO_BEARER, 0, PREFIJO_BEARER.length())) {
            String token = header.substring(PREFIJO_BEARER.length()).trim();
            try {
                UsuarioAutenticado usuario = jwtService.validarToken(token);
                authService.verificarSesionVigente(usuario);

                UsernamePasswordAuthenticationToken auth =
                        UsernamePasswordAuthenticationToken.authenticated(usuario, null, usuario.authorities());
                auth.setDetails(detailsSource.buildDetails(request));
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(auth);
                SecurityContextHolder.setContext(context);
            } catch (MiloException ex) {
                SecurityContextHolder.clearContext();
                request.setAttribute(ATRIBUTO_ERROR_AUTENTICACION, ex);
                log.debug("JWT rechazado en {} {}: {}", request.getMethod(), request.getRequestURI(), ex.getCodigo());
            }
        }
        chain.doFilter(request, response);
    }
}
