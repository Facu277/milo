package com.milo.config.security;

import com.milo.exception.AccesoDenegadoException;
import com.milo.exception.TokenInvalidoException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Acceso al usuario autenticado de la request actual.
 *
 * <p>Es un bean (no utilidades estáticas) para que los servicios lo reciban por
 * constructor y los tests lo mockeen con Mockito sin tocar el {@code SecurityContextHolder}.
 */
@Component
public class AuthContext {

    public Optional<UsuarioAutenticado> usuarioActualOpcional() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof UsuarioAutenticado usuario) {
            return Optional.of(usuario);
        }
        return Optional.empty();
    }

    /** @throws TokenInvalidoException (401) si no hay usuario autenticado */
    public UsuarioAutenticado usuarioActual() {
        return usuarioActualOpcional()
                .orElseThrow(() -> new TokenInvalidoException("Se requiere iniciar sesión."));
    }

    /**
     * {@code negocioId} del ADMIN/EMPLEADO autenticado (claim del JWT).
     *
     * @throws AccesoDenegadoException (403) si el usuario no opera sobre un negocio (OWNER, CLIENTE)
     */
    public UUID negocioIdActual() {
        UsuarioAutenticado usuario = usuarioActual();
        if (usuario.negocioId() == null) {
            throw new AccesoDenegadoException("La operación requiere un usuario de negocio (ADMIN o EMPLEADO).");
        }
        return usuario.negocioId();
    }
}
