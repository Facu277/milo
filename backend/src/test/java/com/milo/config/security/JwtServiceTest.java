package com.milo.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.milo.config.JwtProperties;
import com.milo.domain.enums.RolSistema;
import com.milo.exception.TokenInvalidoException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** JwtService real con propiedades de prueba y tiempo controlado con Clock.fixed. */
class JwtServiceTest {

    private static final String SECRETO = "clave-de-prueba-de-al-menos-32-bytes-para-hs256";
    private static final String OTRO_SECRETO = "otra-clave-distinta-de-al-menos-32-bytes-hs256!!";
    private static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final Instant EMISION = Instant.parse("2026-12-10T13:00:00Z");
    private static final long MINUTOS = 120;

    private static final UUID USUARIO_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID NEGOCIO_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static JwtService servicio(String secreto, String issuer, Instant ahora) {
        return new JwtService(new JwtProperties(secreto, MINUTOS, issuer), Clock.fixed(ahora, ZONA));
    }

    private static JwtService emisor() {
        return servicio(SECRETO, "milo", EMISION);
    }

    private static JwtService validadorEn(Instant ahora) {
        return servicio(SECRETO, "milo", ahora);
    }

    private static SecretKey clave() {
        return Keys.hmacShaKeyFor(SECRETO.getBytes(StandardCharsets.UTF_8));
    }

    private static Claims leerClaims(String token) {
        return Jwts.parser().verifyWith(clave())
                .clock(() -> Date.from(EMISION))
                .build().parseSignedClaims(token).getPayload();
    }

    private static UsuarioAutenticado admin() {
        return new UsuarioAutenticado(USUARIO_ID, "admin@estetica.com", RolSistema.ADMIN, NEGOCIO_ID);
    }

    private static UsuarioAutenticado owner() {
        return new UsuarioAutenticado(USUARIO_ID, "owner@milo.com", RolSistema.OWNER, null);
    }

    private static void assertTokenInvalido(JwtService service, String token, String codigo) {
        assertThatThrownBy(() -> service.validarToken(token))
                .isInstanceOf(TokenInvalidoException.class)
                .extracting(ex -> ((TokenInvalidoException) ex).getCodigo())
                .isEqualTo(codigo);
    }

    // ------------------------------------------------------------------
    // Emisión y claims
    // ------------------------------------------------------------------

    @Test
    void debeEmitirTokenConClaimsDeUsuarioDeNegocio() {
        JwtService.TokenEmitido emitido = emisor().generarToken(admin());

        Claims claims = leerClaims(emitido.token());
        assertThat(claims.getSubject()).isEqualTo(USUARIO_ID.toString());
        assertThat(claims.get(JwtService.CLAIM_ROL, String.class)).isEqualTo("ADMIN");
        assertThat(claims.get(JwtService.CLAIM_EMAIL, String.class)).isEqualTo("admin@estetica.com");
        assertThat(claims.get(JwtService.CLAIM_NEGOCIO_ID, String.class)).isEqualTo(NEGOCIO_ID.toString());
        assertThat(claims.getIssuer()).isEqualTo("milo");
        assertThat(claims.getId()).isNotBlank();
        assertThat(claims.getIssuedAt().toInstant()).isEqualTo(EMISION);
        assertThat(claims.getExpiration().toInstant()).isEqualTo(EMISION.plus(Duration.ofMinutes(MINUTOS)));
    }

    @Test
    void debeOmitirClaimNegocioIdParaOwnerYCliente() {
        Claims owner = leerClaims(emisor().generarToken(owner()).token());
        Claims cliente = leerClaims(emisor().generarToken(
                new UsuarioAutenticado(USUARIO_ID, "juan@mail.com", RolSistema.CLIENTE, null)).token());

        assertThat(owner).doesNotContainKey(JwtService.CLAIM_NEGOCIO_ID);
        assertThat(owner.get(JwtService.CLAIM_ROL, String.class)).isEqualTo("OWNER");
        assertThat(cliente).doesNotContainKey(JwtService.CLAIM_NEGOCIO_ID);
        assertThat(cliente.get(JwtService.CLAIM_ROL, String.class)).isEqualTo("CLIENTE");
    }

    @Test
    void debeInformarExpiracionSegunClockYPropiedades() {
        JwtService service = emisor();

        JwtService.TokenEmitido emitido = service.generarToken(owner());

        assertThat(emitido.expiraEn()).isEqualTo(EMISION.plus(Duration.ofMinutes(120)));
        assertThat(service.getExpiracionSegundos()).isEqualTo(7200L);
    }

    @Test
    void debeGenerarJtiDistintoEnCadaToken() {
        JwtService service = emisor();
        String t1 = service.generarToken(owner()).token();
        String t2 = service.generarToken(owner()).token();

        assertThat(leerClaims(t1).getId()).isNotEqualTo(leerClaims(t2).getId());
    }

    // ------------------------------------------------------------------
    // Validación (roundtrip)
    // ------------------------------------------------------------------

    @Test
    void debeValidarTokenYReconstruirPrincipalConNegocioId() {
        String token = emisor().generarToken(admin()).token();

        UsuarioAutenticado principal = validadorEn(EMISION.plusSeconds(60)).validarToken(token);

        assertThat(principal).isEqualTo(admin());
        assertThat(principal.negocioId()).isEqualTo(NEGOCIO_ID);
    }

    @Test
    void debeValidarTokenYReconstruirPrincipalSinNegocioId() {
        String token = emisor().generarToken(owner()).token();

        UsuarioAutenticado principal = validadorEn(EMISION).validarToken(token);

        assertThat(principal.rol()).isEqualTo(RolSistema.OWNER);
        assertThat(principal.negocioId()).isNull();
    }

    // ------------------------------------------------------------------
    // Expiración
    // ------------------------------------------------------------------

    @Test
    void debeAceptarTokenUnSegundoAntesDeExpirar() {
        String token = emisor().generarToken(admin()).token();
        Instant justoAntes = EMISION.plus(Duration.ofMinutes(MINUTOS)).minusSeconds(1);

        assertThat(validadorEn(justoAntes).validarToken(token).id()).isEqualTo(USUARIO_ID);
    }

    @Test
    void debeRechazarTokenExpiradoConCodigoTokenExpirado() {
        String token = emisor().generarToken(admin()).token();
        Instant despues = EMISION.plus(Duration.ofMinutes(MINUTOS)).plusSeconds(1);

        assertTokenInvalido(validadorEn(despues), token, TokenInvalidoException.CODIGO_EXPIRADO);
    }

    // ------------------------------------------------------------------
    // Integridad y emisor
    // ------------------------------------------------------------------

    @Test
    void debeRechazarFirmaAdulterada() {
        String token = emisor().generarToken(admin()).token();
        int i = token.lastIndexOf('.') + 1;
        char original = token.charAt(i);
        String adulterado = token.substring(0, i) + (original == 'A' ? 'B' : 'A') + token.substring(i + 1);

        assertTokenInvalido(validadorEn(EMISION), adulterado, TokenInvalidoException.CODIGO);
    }

    @Test
    void debeRechazarPayloadAdulteradoParaEscalarRol() {
        String token = emisor().generarToken(admin()).token();
        String[] partes = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8);
        String payloadOwner = payload.replace("\"ADMIN\"", "\"OWNER\"");
        assertThat(payloadOwner).isNotEqualTo(payload);
        String adulterado = partes[0] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(payloadOwner.getBytes(StandardCharsets.UTF_8))
                + "." + partes[2];

        assertTokenInvalido(validadorEn(EMISION), adulterado, TokenInvalidoException.CODIGO);
    }

    @Test
    void debeRechazarTokenFirmadoConOtraClave() {
        String token = servicio(OTRO_SECRETO, "milo", EMISION).generarToken(admin()).token();

        assertTokenInvalido(validadorEn(EMISION), token, TokenInvalidoException.CODIGO);
    }

    @Test
    void debeRechazarEmisorInvalido() {
        String token = servicio(SECRETO, "otro-emisor", EMISION).generarToken(admin()).token();

        assertTokenInvalido(validadorEn(EMISION), token, TokenInvalidoException.CODIGO);
    }

    @Test
    void debeRechazarTokenSinFirmaAlgNone() {
        String sinFirma = Jwts.builder()
                .issuer("milo").subject(USUARIO_ID.toString())
                .claim(JwtService.CLAIM_ROL, "OWNER").claim(JwtService.CLAIM_EMAIL, "x@y.com")
                .expiration(Date.from(EMISION.plusSeconds(600)))
                .compact();

        assertTokenInvalido(validadorEn(EMISION), sinFirma, TokenInvalidoException.CODIGO);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void debeRechazarTokenAusente(String token) {
        assertThatThrownBy(() -> emisor().validarToken(token))
                .isInstanceOf(TokenInvalidoException.class)
                .hasMessageContaining("ausente");
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "abc.def", "abc.def.ghi"})
    void debeRechazarTokenMalFormado(String token) {
        assertTokenInvalido(emisor(), token, TokenInvalidoException.CODIGO);
    }

    // ------------------------------------------------------------------
    // Claims inválidos aunque la firma sea correcta
    // ------------------------------------------------------------------

    private static String firmado(String subject, String rol, String negocioId) {
        return Jwts.builder()
                .issuer("milo")
                .subject(subject)
                .claim(JwtService.CLAIM_EMAIL, "x@y.com")
                .claim(JwtService.CLAIM_ROL, rol)
                .claim(JwtService.CLAIM_NEGOCIO_ID, negocioId)
                .issuedAt(Date.from(EMISION))
                .expiration(Date.from(EMISION.plusSeconds(600)))
                .signWith(clave(), Jwts.SIG.HS256)
                .compact();
    }

    @Test
    void debeRechazarRolDesconocido() {
        assertTokenInvalido(validadorEn(EMISION), firmado(USUARIO_ID.toString(), "SUPERUSER", null),
                TokenInvalidoException.CODIGO);
    }

    @Test
    void debeRechazarTokenSinRol() {
        assertTokenInvalido(validadorEn(EMISION), firmado(USUARIO_ID.toString(), null, null),
                TokenInvalidoException.CODIGO);
    }

    @Test
    void debeRechazarSubjectQueNoEsUuid() {
        assertTokenInvalido(validadorEn(EMISION), firmado("no-es-uuid", "OWNER", null),
                TokenInvalidoException.CODIGO);
    }

    @Test
    void debeRechazarAdminSinNegocioIdPorInvarianteMultiTenant() {
        assertTokenInvalido(validadorEn(EMISION), firmado(USUARIO_ID.toString(), "ADMIN", null),
                TokenInvalidoException.CODIGO);
    }

    @Test
    void debeRechazarClienteConNegocioId() {
        assertTokenInvalido(validadorEn(EMISION),
                firmado(USUARIO_ID.toString(), "CLIENTE", NEGOCIO_ID.toString()), TokenInvalidoException.CODIGO);
    }

    @Test
    void debeRechazarNegocioIdQueNoEsUuid() {
        assertTokenInvalido(validadorEn(EMISION), firmado(USUARIO_ID.toString(), "ADMIN", "negocio-x"),
                TokenInvalidoException.CODIGO);
    }

    // ------------------------------------------------------------------
    // Configuración
    // ------------------------------------------------------------------

    @Test
    void debeRechazarSecretoDeMenosDe32Bytes() {
        assertThatThrownBy(() -> servicio("corto-de-31-bytes-xxxxxxxxxxxxx", "milo", EMISION))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32");
    }

    @Test
    void debeAceptarSecretoDeExactamente32Bytes() {
        String exacto = "a".repeat(32);
        JwtService service = servicio(exacto, "milo", EMISION);

        assertThat(service.validarToken(service.generarToken(owner()).token()).id()).isEqualTo(USUARIO_ID);
    }

    @Test
    void propiedadesNoExponenElSecretoEnToString() {
        assertThat(new JwtProperties(SECRETO, MINUTOS, "milo").toString()).doesNotContain(SECRETO);
    }
}
