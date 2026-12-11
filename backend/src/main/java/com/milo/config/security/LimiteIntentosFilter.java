package com.milo.config.security;

import com.milo.config.LimiteIntentosProperties;
import com.milo.exception.DemasiadosIntentosException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Límite de intentos por IP y endpoint (ventana fija) para los POST públicos: login,
 * registro de cliente y registro de negocio. Frena fuerza bruta de contraseñas y la
 * enumeración de emails vía el 409 de "email ya registrado".
 *
 * <p>Estado en memoria: alcanza para una sola instancia (MVP). Con varias réplicas habría que
 * moverlo a un almacén compartido. Usa {@code getRemoteAddr()}: detrás de un proxy inverso se
 * debe configurar {@code server.forward-headers-strategy} para que refleje la IP real.
 */
public class LimiteIntentosFilter extends OncePerRequestFilter {

    private static final int LIMPIAR_CADA = 1_000;

    private final Set<String> rutasLimitadas;
    private final LimiteIntentosProperties properties;
    private final Clock clock;
    private final HandlerExceptionResolver resolver;
    private final Map<String, Ventana> ventanas = new ConcurrentHashMap<>();

    private record Ventana(Instant inicio, int intentos) {
    }

    public LimiteIntentosFilter(Set<String> rutasLimitadas, LimiteIntentosProperties properties, Clock clock,
            HandlerExceptionResolver resolver) {
        this.rutasLimitadas = Set.copyOf(rutasLimitadas);
        this.properties = properties;
        this.clock = clock;
        this.resolver = resolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || !rutasLimitadas.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Instant ahora = clock.instant();
        String clave = request.getRemoteAddr() + "|" + request.getRequestURI();
        Ventana v = ventanas.compute(clave, (k, actual) -> actual == null || vencida(actual, ahora)
                ? new Ventana(ahora, 1)
                : new Ventana(actual.inicio(), actual.intentos() + 1));
        if (ventanas.size() > LIMPIAR_CADA) {
            ventanas.values().removeIf(x -> vencida(x, ahora));
        }
        if (v.intentos() > properties.maximo()) {
            long segundos = Math.max(1, properties.ventana().minusSeconds(ahora.getEpochSecond()
                    - v.inicio().getEpochSecond()).toSeconds());
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(segundos));
            resolver.resolveException(request, response, null, new DemasiadosIntentosException(segundos));
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean vencida(Ventana v, Instant ahora) {
        return !ahora.isBefore(v.inicio().plus(properties.ventana()));
    }
}
