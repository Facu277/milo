package com.milo.config.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

/**
 * 401 en JSON ({@code ProblemDetail}) para requests no autenticadas a endpoints protegidos.
 *
 * <p>Delega en el {@code GlobalExceptionHandler} vía {@link HandlerExceptionResolver}. Si el
 * filtro JWT dejó un motivo concreto (token expirado, negocio deshabilitado...) se responde
 * con ese motivo (y su status: p. ej. 403 para negocio deshabilitado).
 */
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final HandlerExceptionResolver resolver;

    public RestAuthenticationEntryPoint(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        Object motivo = request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_ERROR_AUTENTICACION);
        Exception aResolver = motivo instanceof Exception ex ? ex : authException;
        ModelAndView resuelto = resolver.resolveException(request, response, null, aResolver);
        if (resuelto == null && !response.isCommitted()) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
        }
    }
}
