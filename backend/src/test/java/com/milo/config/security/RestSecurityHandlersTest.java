package com.milo.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.milo.exception.NegocioDeshabilitadoException;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

/** RestAuthenticationEntryPoint y RestAccessDeniedHandler con el resolver mockeado. */
@ExtendWith(MockitoExtension.class)
class RestSecurityHandlersTest {

    @Mock
    private HandlerExceptionResolver resolver;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest("GET", "/api/v1/admin/servicios");
        response = new MockHttpServletResponse();
    }

    @Test
    void entryPointDelegaElMotivoDejadoPorElFiltroJwt() throws Exception {
        NegocioDeshabilitadoException motivo = new NegocioDeshabilitadoException("Estética Belgrano");
        request.setAttribute(JwtAuthenticationFilter.ATRIBUTO_ERROR_AUTENTICACION, motivo);
        when(resolver.resolveException(eq(request), eq(response), isNull(), eq(motivo)))
                .thenReturn(new ModelAndView());

        new RestAuthenticationEntryPoint(resolver).commence(request, response,
                new InsufficientAuthenticationException("anonimo"));

        verify(resolver).resolveException(request, response, null, motivo);
        assertThat(response.getStatus()).isEqualTo(200); // lo escribe el resolver, no sendError
    }

    @Test
    void entryPointSinMotivoDelegaLaAuthenticationException() throws Exception {
        InsufficientAuthenticationException authEx = new InsufficientAuthenticationException("anonimo");
        when(resolver.resolveException(request, response, null, authEx)).thenReturn(new ModelAndView());

        new RestAuthenticationEntryPoint(resolver).commence(request, response, authEx);

        verify(resolver).resolveException(request, response, null, authEx);
    }

    @Test
    void entryPointRespondeConSendError401SiNadieResuelve() throws Exception {
        when(resolver.resolveException(any(), any(), any(), any())).thenReturn(null);

        new RestAuthenticationEntryPoint(resolver).commence(request, response,
                new InsufficientAuthenticationException("anonimo"));

        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
    }

    @Test
    void accessDeniedHandlerDelegaEnElResolver() throws Exception {
        AccessDeniedException ex = new AccessDeniedException("rol insuficiente");
        when(resolver.resolveException(request, response, null, ex)).thenReturn(new ModelAndView());

        new RestAccessDeniedHandler(resolver).handle(request, response, ex);

        verify(resolver).resolveException(request, response, null, ex);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void accessDeniedHandlerRespondeConSendError403SiNadieResuelve() throws Exception {
        when(resolver.resolveException(any(), any(), any(), any())).thenReturn(null);

        new RestAccessDeniedHandler(resolver).handle(request, response, new AccessDeniedException("x"));

        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_FORBIDDEN);
    }
}
