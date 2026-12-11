package com.milo.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.milo.domain.enums.RolSistema;
import com.milo.exception.NegocioDeshabilitadoException;
import com.milo.exception.TokenInvalidoException;
import com.milo.service.AuthService;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final UsuarioAutenticado ADMIN = new UsuarioAutenticado(
            UUID.randomUUID(), "admin@estetica.com", RolSistema.ADMIN, UUID.randomUUID());

    @Mock
    private JwtService jwtService;
    @Mock
    private AuthService authService;

    private JwtAuthenticationFilter filter;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private MockFilterChain chain;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        filter = new JwtAuthenticationFilter(jwtService, authService);
        request = new MockHttpServletRequest("GET", "/api/v1/auth/me");
        response = new MockHttpServletResponse();
        chain = new MockFilterChain();
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void sinHeaderContinuaComoAnonimo() throws Exception {
        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isSameAs(request);
        verifyNoInteractions(jwtService, authService);
    }

    @Test
    void headerQueNoEsBearerSeIgnora() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz");

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isSameAs(request);
        verifyNoInteractions(jwtService, authService);
    }

    @Test
    void tokenValidoYSesionVigenteAutenticaConElRolDelToken() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer token-ok");
        when(jwtService.validarToken("token-ok")).thenReturn(ADMIN);

        filter.doFilter(request, response, chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.isAuthenticated()).isTrue();
        assertThat(auth.getPrincipal()).isEqualTo(ADMIN);
        assertThat(auth.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_ADMIN");
        assertThat(auth.getCredentials()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_ERROR_AUTENTICACION)).isNull();
        assertThat(chain.getRequest()).isSameAs(request);
        verify(authService).verificarSesionVigente(ADMIN);
    }

    @Test
    void prefijoBearerEsInsensibleAMayusculasYSeRecortaElToken() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "bearer   token-ok  ");
        when(jwtService.validarToken("token-ok")).thenReturn(ADMIN);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(ADMIN);
    }

    @Test
    void tokenInvalidoDejaRequestAnonimaConMotivoYSigueLaCadena() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer adulterado");
        TokenInvalidoException motivo = new TokenInvalidoException("Token de autenticación inválido.");
        when(jwtService.validarToken("adulterado")).thenThrow(motivo);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_ERROR_AUTENTICACION)).isSameAs(motivo);
        assertThat(chain.getRequest()).isSameAs(request);
        verify(authService, never()).verificarSesionVigente(any());
    }

    @Test
    void tokenDeNegocioDeshabilitadoNoAutenticaYGuardaElMotivo() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer token-previo");
        when(jwtService.validarToken("token-previo")).thenReturn(ADMIN);
        NegocioDeshabilitadoException motivo = new NegocioDeshabilitadoException("Estética Belgrano");
        doThrow(motivo).when(authService).verificarSesionVigente(ADMIN);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_ERROR_AUTENTICACION)).isSameAs(motivo);
        assertThat(chain.getRequest()).isSameAs(request);
    }

    @Test
    void tokenRechazadoLimpiaUnContextoPrevio() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("otro", null, "ROLE_OWNER"));
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer vencido");
        when(jwtService.validarToken("vencido")).thenThrow(TokenInvalidoException.expirado());

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
