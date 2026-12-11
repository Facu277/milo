package com.milo.config.security;

import com.milo.config.JwtProperties;
import com.milo.domain.enums.RolSistema;
import com.milo.exception.TokenInvalidoException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

/**
 * Emisión y validación de JWT HS256 (jjwt 0.12).
 *
 * <p>Claims: {@code sub} = id del usuario, {@code email}, {@code rol} y {@code negocioId}
 * (solo ADMIN/EMPLEADO; jjwt omite los claims nulos, así que en OWNER/CLIENTE no aparece y
 * se interpreta como {@code null}). Además {@code iss}, {@code iat}, {@code exp} y {@code jti}.
 *
 * <p>El tiempo se toma del {@link Clock} inyectado, tanto al firmar como al validar la
 * expiración, para que sea controlable en tests.
 */
@Service
public class JwtService {

    static final String CLAIM_EMAIL = "email";
    static final String CLAIM_ROL = "rol";
    static final String CLAIM_NEGOCIO_ID = "negocioId";
    static final int LONGITUD_MINIMA_SECRETO_BYTES = 32;

    private final JwtProperties props;
    private final Clock clock;
    private final SecretKey clave;

    /** Token firmado y su instante de expiración. */
    public record TokenEmitido(String token, Instant expiraEn) {
    }

    public JwtService(JwtProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
        byte[] secreto = props.secret().getBytes(StandardCharsets.UTF_8);
        if (secreto.length < LONGITUD_MINIMA_SECRETO_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET debe tener al menos " + LONGITUD_MINIMA_SECRETO_BYTES + " bytes (256 bits) para HS256");
        }
        this.clave = Keys.hmacShaKeyFor(secreto);
    }

    public TokenEmitido generarToken(UsuarioAutenticado usuario) {
        Instant ahora = clock.instant();
        Instant expiraEn = ahora.plus(props.expiracion());
        String token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(props.issuer())
                .subject(usuario.id().toString())
                .claim(CLAIM_EMAIL, usuario.email())
                .claim(CLAIM_ROL, usuario.rol().name())
                .claim(CLAIM_NEGOCIO_ID, usuario.negocioId() != null ? usuario.negocioId().toString() : null)
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(expiraEn))
                .signWith(clave, Jwts.SIG.HS256)
                .compact();
        return new TokenEmitido(token, expiraEn);
    }

    /**
     * Valida firma, emisor y expiración, y reconstruye el principal.
     *
     * @throws TokenInvalidoException (401) si el token es inválido o expiró
     */
    public UsuarioAutenticado validarToken(String token) {
        if (token == null || token.isBlank()) {
            throw new TokenInvalidoException("Token de autenticación ausente.");
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(clave)
                    .requireIssuer(props.issuer())
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            UUID id = UUID.fromString(claims.getSubject());
            String email = claims.get(CLAIM_EMAIL, String.class);
            RolSistema rol = RolSistema.valueOf(claims.get(CLAIM_ROL, String.class));
            String negocioId = claims.get(CLAIM_NEGOCIO_ID, String.class);
            return new UsuarioAutenticado(id, email, rol, negocioId != null ? UUID.fromString(negocioId) : null);
        } catch (ExpiredJwtException ex) {
            throw TokenInvalidoException.expirado();
        } catch (JwtException | IllegalArgumentException | NullPointerException ex) {
            // Firma inválida, mal formado, claims faltantes o con formato incorrecto.
            throw new TokenInvalidoException("Token de autenticación inválido.");
        }
    }

    public long getExpiracionSegundos() {
        return props.expiracion().toSeconds();
    }
}
