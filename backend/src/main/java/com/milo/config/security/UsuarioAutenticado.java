package com.milo.config.security;

import com.milo.domain.enums.RolSistema;
import java.security.Principal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Principal de Spring Security construido a partir de los claims del JWT.
 *
 * <p>Invariante multi-tenant: ADMIN y EMPLEADO siempre tienen {@code negocioId};
 * OWNER y CLIENTE nunca. Los servicios deben tomar el {@code negocioId} de acá (vía
 * {@link AuthContext}), jamás del body del request.
 */
public record UsuarioAutenticado(UUID id, String email, RolSistema rol, UUID negocioId) implements Principal {

    public UsuarioAutenticado {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(rol, "rol");
        if (esRolDeNegocio(rol) && negocioId == null) {
            throw new IllegalArgumentException("El rol " + rol + " requiere negocioId");
        }
        if (!esRolDeNegocio(rol) && negocioId != null) {
            throw new IllegalArgumentException("El rol " + rol + " no admite negocioId");
        }
    }

    public static boolean esRolDeNegocio(RolSistema rol) {
        return rol == RolSistema.ADMIN || rol == RolSistema.EMPLEADO;
    }

    public boolean tieneRol(RolSistema otro) {
        return rol == otro;
    }

    public List<GrantedAuthority> authorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + rol.name()));
    }

    /** Nombre del principal: el id (coincide con el {@code sub} del JWT). */
    @Override
    public String getName() {
        return id.toString();
    }
}
