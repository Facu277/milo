package com.milo.config.security;

import com.milo.exception.DemasiadosIntentosException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Pattern;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Límite de intentos (ventana fija, {@link LimitadorVentanaFija}) para un conjunto de rutas.
 * Responde 429 {@code DEMASIADOS_INTENTOS} con {@code Retry-After} vía el
 * {@code GlobalExceptionHandler}.
 *
 * <h2>Match sobre el path normalizado</h2>
 * Cada ruta se compara con {@link PathPatternRequestMatcher}, el mismo mecanismo que usan las
 * reglas de Spring Security y el ruteo de Spring MVC: el path se decodifica por segmento y se
 * quitan los parámetros de matriz. Así {@code /api/v1/auth/%6Cogin} o
 * {@code /api/v1/auth/registro-client%65}, que MVC enruta al mismo controller, también cuentan.
 * La clave del contador usa la ruta canónica de la regla (no el URI crudo), de modo que todas las
 * variantes codificadas comparten contador.
 *
 * <h2>Alcances</h2>
 * <ul>
 *   <li>{@link Alcance#IP}: endpoints públicos (antes del filtro JWT). Clave = IP remota; las IPv6
 *       se agrupan por prefijo /64 (un mismo cliente suele disponer de un /64 completo y podría
 *       rotar direcciones para esquivar el límite).</li>
 *   <li>{@link Alcance#USUARIO}: operaciones sensibles autenticadas (después del filtro JWT).
 *       Clave = {@code sub} del JWT. Sin usuario autenticado no cuenta: la request termina en
 *       401/403 en la autorización.</li>
 * </ul>
 *
 * <p>Usa {@code getRemoteAddr()}: detrás de un proxy inverso configurar
 * {@code server.forward-headers-strategy} (ver application.yml) para que refleje la IP real del
 * cliente; sin proxy debe quedar sin configurar, o cualquiera podría falsificar su IP con
 * {@code X-Forwarded-For}.
 */
public class LimiteIntentosFilter extends OncePerRequestFilter {

    /** Cómo se identifica a quien hace la request. */
    public enum Alcance {
        IP,
        USUARIO
    }

    /** Ruta limitada: método HTTP + patrón (literal o con variables, sintaxis de PathPattern). */
    public record Regla(HttpMethod metodo, String patron) {

        public Regla {
            Objects.requireNonNull(metodo, "metodo");
            Objects.requireNonNull(patron, "patron");
        }

        String clave() {
            return metodo.name() + " " + patron;
        }
    }

    private record ReglaCompilada(Regla regla, PathPatternRequestMatcher matcher) {
    }

    /** Hexadecimal, ':' y '.', con zona opcional ({@code %eth0}): nunca un nombre de host. */
    private static final Pattern LITERAL_IPV6 = Pattern.compile("^[0-9A-Fa-f:.]+(%[0-9A-Za-z_.-]+)?$");

    private final Alcance alcance;
    private final List<ReglaCompilada> reglas;
    private final LimitadorVentanaFija limitador;
    private final HandlerExceptionResolver resolver;

    public LimiteIntentosFilter(Alcance alcance, List<Regla> reglas, LimitadorVentanaFija limitador,
            HandlerExceptionResolver resolver) {
        this.alcance = Objects.requireNonNull(alcance, "alcance");
        this.reglas = reglas.stream()
                .map(r -> new ReglaCompilada(r, PathPatternRequestMatcher.pathPattern(r.metodo(), r.patron())))
                .toList();
        this.limitador = Objects.requireNonNull(limitador, "limitador");
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    /**
     * Dos instancias de esta clase conviven en la cadena (una por alcance): cada una necesita su
     * propio atributo "ya filtrado", si no la segunda se saltearía por la marca de la primera.
     */
    @Override
    protected String getAlreadyFilteredAttributeName() {
        return super.getAlreadyFilteredAttributeName() + "." + alcance.name();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return reglaQueAplica(request).isEmpty();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<Regla> regla = reglaQueAplica(request);
        Optional<String> sujeto = sujeto(request);
        if (regla.isPresent() && sujeto.isPresent()) {
            OptionalLong espera = limitador.registrar(sujeto.get() + "|" + regla.get().clave());
            if (espera.isPresent()) {
                resolver.resolveException(request, response, null,
                        new DemasiadosIntentosException(espera.getAsLong()));
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private Optional<Regla> reglaQueAplica(HttpServletRequest request) {
        return reglas.stream()
                .filter(r -> r.matcher().matches(request))
                .map(ReglaCompilada::regla)
                .findFirst();
    }

    private Optional<String> sujeto(HttpServletRequest request) {
        return switch (alcance) {
            case IP -> Optional.of("ip:" + claveIp(request.getRemoteAddr()));
            case USUARIO -> {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                yield auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof UsuarioAutenticado u
                        ? Optional.of("sub:" + u.id())
                        : Optional.empty();
            }
        };
    }

    /**
     * IPv4 tal cual; IPv6 reducida a su prefijo /64. Solo se parsean literales IPv6 (contienen
     * {@code ':'}), así {@link InetAddress#getByName} nunca resuelve nombres por DNS.
     */
    static String claveIp(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return "desconocida";
        }
        String literal = remoteAddr.startsWith("[") && remoteAddr.endsWith("]")
                ? remoteAddr.substring(1, remoteAddr.length() - 1)
                : remoteAddr;
        if (literal.indexOf(':') < 0 || !LITERAL_IPV6.matcher(literal).matches()) {
            return remoteAddr;
        }
        try {
            // Entre corchetes el JDK exige un literal IPv6: si no lo es, falla sin consultar DNS.
            InetAddress direccion = InetAddress.getByName("[" + literal + "]");
            if (direccion instanceof Inet6Address) {
                byte[] bytes = direccion.getAddress();
                HexFormat hex = HexFormat.of();
                StringBuilder prefijo = new StringBuilder();
                for (int i = 0; i < 8; i += 2) {
                    prefijo.append(hex.toHexDigits(bytes[i])).append(hex.toHexDigits(bytes[i + 1])).append(':');
                }
                return prefijo.append(":/64").toString();
            }
            // IPv4 mapeada en IPv6 (::ffff:a.b.c.d): Java la devuelve como Inet4Address.
            return direccion.getHostAddress();
        } catch (UnknownHostException | IllegalArgumentException ex) {
            return remoteAddr;
        }
    }
}
