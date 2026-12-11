package com.milo.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.milo.config.security.LimiteIntentosFilter.Alcance;
import com.milo.config.security.LimiteIntentosFilter.Regla;
import com.milo.domain.enums.RolSistema;
import com.milo.exception.DemasiadosIntentosException;
import jakarta.servlet.FilterChain;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerExceptionResolver;

@DisplayName("LimiteIntentosFilter")
class LimiteIntentosFilterTest {

    private static final String LOGIN = "/api/v1/auth/login";
    private static final String REGISTRO = "/api/v1/auth/registro-cliente";
    private static final String RECTIFICAR = "/api/v1/clientes/me/privacidad/rectificar";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-11T13:00:00Z"));
    private final HandlerExceptionResolver resolver = mock(HandlerExceptionResolver.class);
    private LimitadorVentanaFija limitador;
    private LimiteIntentosFilter filter;

    @BeforeEach
    void setUp() {
        limitador = new LimitadorVentanaFija("test", 3, Duration.ofSeconds(60), 1_000, clock);
        filter = new LimiteIntentosFilter(Alcance.IP,
                List.of(new Regla(HttpMethod.POST, LOGIN), new Regla(HttpMethod.POST, REGISTRO)), limitador, resolver);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("alcance IP")
    class PorIp {

        @Test
        void dejaPasarHastaElMaximoYAlSiguienteResuelve429ConLosSegundosRestantes() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 3; i++) {
                filter.doFilter(post(LOGIN, "10.0.0.1"), new MockHttpServletResponse(), chain);
            }
            clock.avanzar(Duration.ofSeconds(20));

            filter.doFilter(post(LOGIN, "10.0.0.1"), new MockHttpServletResponse(), chain);

            verify(chain, times(3)).doFilter(any(), any());
            verify(resolver).resolveException(any(), any(), isNull(),
                    argThat(e -> e instanceof DemasiadosIntentosException d && d.getReintentarEnSegundos() == 40));
        }

        @Test
        void laVentanaSeReiniciaAlVencer() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 4; i++) {
                filter.doFilter(post(LOGIN, "10.0.0.1"), new MockHttpServletResponse(), chain);
            }
            clock.avanzar(Duration.ofSeconds(60));

            filter.doFilter(post(LOGIN, "10.0.0.1"), new MockHttpServletResponse(), chain);

            verify(chain, times(4)).doFilter(any(), any());
        }

        @Test
        void cadaIpTieneSuPropioContador() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 3; i++) {
                filter.doFilter(post(LOGIN, "10.0.0.1"), new MockHttpServletResponse(), chain);
            }

            filter.doFilter(post(LOGIN, "10.0.0.2"), new MockHttpServletResponse(), chain);

            verify(chain, times(4)).doFilter(any(), any());
            verify(resolver, never()).resolveException(any(), any(), any(), any());
        }

        @Test
        void cadaEndpointTieneSuPropioContador() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 3; i++) {
                filter.doFilter(post(LOGIN, "10.0.0.1"), new MockHttpServletResponse(), chain);
            }

            filter.doFilter(post(REGISTRO, "10.0.0.1"), new MockHttpServletResponse(), chain);

            verify(chain, times(4)).doFilter(any(), any());
        }

        @Test
        void noLimitaGetNiRutasNoListadas() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 10; i++) {
                MockHttpServletRequest get = post(LOGIN, "10.0.0.1");
                get.setMethod("GET");
                filter.doFilter(get, new MockHttpServletResponse(), chain);
                filter.doFilter(post("/api/v1/clientes/me/turnos", "10.0.0.1"), new MockHttpServletResponse(), chain);
            }

            verify(chain, times(20)).doFilter(any(), any());
            verify(resolver, never()).resolveException(any(), any(), any(), any());
            assertThat(limitador.tamanio()).isZero();
        }

        /** Bloqueante de QA: el URI crudo con caracteres codificados esquivaba el límite. */
        @ParameterizedTest
        @ValueSource(strings = {"/api/v1/auth/%6Cogin", "/api/v1/auth/l%6Fgin", "/api/v1/auth/%6c%6f%67%69%6e",
                "/api/v1/%61uth/login"})
        void lasVariantesCodificadasCompartenElContadorDeLaRutaCanonica(String codificada) throws Exception {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 3; i++) {
                filter.doFilter(post(LOGIN, "10.0.0.1"), new MockHttpServletResponse(), chain);
            }

            filter.doFilter(post(codificada, "10.0.0.1"), new MockHttpServletResponse(), chain);

            verify(chain, times(3)).doFilter(any(), any());
            verify(resolver).resolveException(any(), any(), isNull(), any(DemasiadosIntentosException.class));
        }

        @Test
        void soloCodificadasTambienCuentanYAgotanElLimite() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 3; i++) {
                filter.doFilter(post("/api/v1/auth/registro-client%65", "10.0.0.1"), new MockHttpServletResponse(),
                        chain);
            }

            filter.doFilter(post(REGISTRO, "10.0.0.1"), new MockHttpServletResponse(), chain);

            verify(chain, times(3)).doFilter(any(), any());
            verify(resolver).resolveException(any(), any(), isNull(), any(DemasiadosIntentosException.class));
            assertThat(limitador.tamanio()).isEqualTo(1);
        }

        @Test
        void ipv6DelMismoPrefijo64CompartenContador() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            filter.doFilter(post(LOGIN, "2001:db8:abcd:12::1"), new MockHttpServletResponse(), chain);
            filter.doFilter(post(LOGIN, "2001:db8:abcd:12:ffff:ffff:ffff:fffe"), new MockHttpServletResponse(), chain);
            filter.doFilter(post(LOGIN, "[2001:0db8:abcd:0012:0:0:0:99]"), new MockHttpServletResponse(), chain);

            filter.doFilter(post(LOGIN, "2001:db8:abcd:12::abcd"), new MockHttpServletResponse(), chain);

            verify(chain, times(3)).doFilter(any(), any());
            verify(resolver).resolveException(any(), any(), isNull(), any(DemasiadosIntentosException.class));
        }

        @Test
        void ipv6DeOtroPrefijo64TieneSuPropioContador() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 3; i++) {
                filter.doFilter(post(LOGIN, "2001:db8:abcd:12::" + (i + 1)), new MockHttpServletResponse(), chain);
            }

            filter.doFilter(post(LOGIN, "2001:db8:abcd:13::1"), new MockHttpServletResponse(), chain);

            verify(chain, times(4)).doFilter(any(), any());
        }
    }

    @Nested
    @DisplayName("claveIp")
    class ClaveIp {

        @ParameterizedTest
        @CsvSource({
                "10.0.0.1, 10.0.0.1",
                "2001:db8:abcd:12::1, 2001:0db8:abcd:0012::/64",
                "[2001:db8:abcd:12::1], 2001:0db8:abcd:0012::/64",
                "fe80::1%1, fe80:0000:0000:0000::/64",
                "::ffff:192.168.0.10, 192.168.0.10",
                "no-es-una-ip, no-es-una-ip",
                "cafe:bad, cafe:bad"})
        void normalizaIpv4YAgrupaIpv6Por64(String remoteAddr, String esperada) {
            assertThat(LimiteIntentosFilter.claveIp(remoteAddr)).isEqualTo(esperada);
        }

        @Test
        void nombreDeHostConDosPuntosNoSeResuelvePorDns() {
            assertThat(LimiteIntentosFilter.claveIp("host.invalido:8080")).isEqualTo("host.invalido:8080");
        }

        @Test
        void vaciaONulaUsaUnaClaveFija() {
            assertThat(LimiteIntentosFilter.claveIp(null)).isEqualTo("desconocida");
            assertThat(LimiteIntentosFilter.claveIp(" ")).isEqualTo("desconocida");
        }
    }

    @Nested
    @DisplayName("alcance USUARIO (sub del JWT)")
    class PorUsuario {

        private LimiteIntentosFilter porUsuario;

        @BeforeEach
        void setUp() {
            porUsuario = new LimiteIntentosFilter(Alcance.USUARIO,
                    List.of(new Regla(HttpMethod.PATCH, RECTIFICAR)), limitador, resolver);
        }

        @Test
        void limitaPorSubSinImportarLaIp() throws Exception {
            autenticar(UUID.fromString("30000000-0000-0000-0000-000000000001"));
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 3; i++) {
                porUsuario.doFilter(request("PATCH", RECTIFICAR, "10.0.0." + i), new MockHttpServletResponse(), chain);
            }

            porUsuario.doFilter(request("PATCH", RECTIFICAR, "10.9.9.9"), new MockHttpServletResponse(), chain);

            verify(chain, times(3)).doFilter(any(), any());
            verify(resolver).resolveException(any(), any(), isNull(), any(DemasiadosIntentosException.class));
        }

        @Test
        void otroUsuarioDesdeLaMismaIpNoSeVeAfectado() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            autenticar(UUID.fromString("30000000-0000-0000-0000-000000000001"));
            for (int i = 0; i < 4; i++) {
                porUsuario.doFilter(request("PATCH", RECTIFICAR, "10.0.0.1"), new MockHttpServletResponse(), chain);
            }
            autenticar(UUID.fromString("30000000-0000-0000-0000-000000000002"));

            porUsuario.doFilter(request("PATCH", RECTIFICAR, "10.0.0.1"), new MockHttpServletResponse(), chain);

            verify(chain, times(4)).doFilter(any(), any());
        }

        @Test
        void sinUsuarioAutenticadoNoCuentaYDejaQueLaAutorizacionResponda() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 10; i++) {
                porUsuario.doFilter(request("PATCH", RECTIFICAR, "10.0.0.1"), new MockHttpServletResponse(), chain);
            }

            verify(chain, times(10)).doFilter(any(), any());
            verify(resolver, never()).resolveException(any(), any(), any(), any());
            assertThat(limitador.tamanio()).isZero();
        }

        @Test
        void otroMetodoSobreLaMismaRutaNoSeLimita() throws Exception {
            autenticar(UUID.randomUUID());
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 10; i++) {
                porUsuario.doFilter(request("GET", RECTIFICAR, "10.0.0.1"), new MockHttpServletResponse(), chain);
            }

            verify(chain, times(10)).doFilter(any(), any());
        }

        @Test
        void conviveConElFiltroPorIpEnLaMismaRequest() throws Exception {
            // OncePerRequestFilter marca la request como "ya filtrada": cada alcance usa su propio atributo.
            autenticar(UUID.randomUUID());
            LimiteIntentosFilter porIp = new LimiteIntentosFilter(Alcance.IP,
                    List.of(new Regla(HttpMethod.PATCH, RECTIFICAR)), limitador, resolver);
            MockHttpServletRequest request = request("PATCH", RECTIFICAR, "10.0.0.1");
            FilterChain fin = mock(FilterChain.class);

            porIp.doFilter(request, new MockHttpServletResponse(),
                    (req, res) -> porUsuario.doFilter(req, res, fin));

            verify(fin).doFilter(any(), any());
            assertThat(limitador.tamanio()).isEqualTo(2);
        }

        private void autenticar(UUID id) {
            UsuarioAutenticado usuario = new UsuarioAutenticado(id, "c@x.test", RolSistema.CLIENTE, null);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(usuario, null,
                    usuario.authorities()));
            SecurityContextHolder.setContext(context);
        }
    }

    private static MockHttpServletRequest post(String uri, String ip) {
        return request("POST", uri, ip);
    }

    private static MockHttpServletRequest request(String metodo, String uri, String ip) {
        MockHttpServletRequest r = new MockHttpServletRequest(metodo, uri);
        r.setRemoteAddr(ip);
        return r;
    }

    static final class MutableClock extends Clock {
        private Instant ahora;

        MutableClock(Instant ahora) {
            this.ahora = ahora;
        }

        void avanzar(Duration d) {
            ahora = ahora.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("America/Argentina/Buenos_Aires");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }
}
