package com.milo.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.milo.config.LimiteIntentosProperties;
import com.milo.exception.DemasiadosIntentosException;
import jakarta.servlet.FilterChain;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerExceptionResolver;

@DisplayName("LimiteIntentosFilter")
class LimiteIntentosFilterTest {

    private static final String LOGIN = "/api/v1/auth/login";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-11T13:00:00Z"));
    private final HandlerExceptionResolver resolver = mock(HandlerExceptionResolver.class);
    private LimiteIntentosFilter filter;

    @BeforeEach
    void setUp() {
        filter = new LimiteIntentosFilter(Set.of(LOGIN), new LimiteIntentosProperties(3, 60), clock, resolver);
    }

    @Test
    void dejaPasarHastaElMaximoYAlSiguienteResponde429ConRetryAfter() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        for (int i = 0; i < 3; i++) {
            filter.doFilter(post(LOGIN, "10.0.0.1"), new MockHttpServletResponse(), chain);
        }
        clock.avanzar(Duration.ofSeconds(20));
        MockHttpServletResponse bloqueada = new MockHttpServletResponse();

        filter.doFilter(post(LOGIN, "10.0.0.1"), bloqueada, chain);

        verify(chain, times(3)).doFilter(any(), any());
        assertThat(bloqueada.getHeader("Retry-After")).isEqualTo("40");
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
    }

    private static MockHttpServletRequest post(String uri, String ip) {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", uri);
        r.setRemoteAddr(ip);
        return r;
    }

    private static final class MutableClock extends Clock {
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
