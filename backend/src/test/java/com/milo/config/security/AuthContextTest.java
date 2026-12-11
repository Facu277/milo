package com.milo.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.milo.domain.enums.RolSistema;
import com.milo.exception.AccesoDenegadoException;
import com.milo.exception.TokenInvalidoException;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/** AuthContext y las invariantes multi-tenant de UsuarioAutenticado. */
class AuthContextTest {

    private final AuthContext authContext = new AuthContext();

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static void autenticar(UsuarioAutenticado usuario) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(usuario, null, usuario.authorities()));
    }

    @Test
    void devuelveElUsuarioYElNegocioIdDelAdminAutenticado() {
        UUID negocioId = UUID.randomUUID();
        UsuarioAutenticado admin = new UsuarioAutenticado(UUID.randomUUID(), "a@b.com", RolSistema.ADMIN, negocioId);
        autenticar(admin);

        assertThat(authContext.usuarioActual()).isEqualTo(admin);
        assertThat(authContext.negocioIdActual()).isEqualTo(negocioId);
    }

    @Test
    void sinAutenticacionLanzaTokenInvalido() {
        assertThat(authContext.usuarioActualOpcional()).isEmpty();
        assertThatThrownBy(authContext::usuarioActual).isInstanceOf(TokenInvalidoException.class);
        assertThatThrownBy(authContext::negocioIdActual).isInstanceOf(TokenInvalidoException.class);
    }

    @Test
    void principalQueNoEsUsuarioAutenticadoSeIgnora() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("anon", null, "ROLE_X"));

        assertThat(authContext.usuarioActualOpcional()).isEmpty();
    }

    @Test
    void ownerNoTieneNegocioIdYLanzaAccesoDenegado() {
        autenticar(new UsuarioAutenticado(UUID.randomUUID(), "o@milo.com", RolSistema.OWNER, null));

        assertThatThrownBy(authContext::negocioIdActual).isInstanceOf(AccesoDenegadoException.class);
    }

    @Test
    void rolDeNegocioSinNegocioIdEsInvalido() {
        assertThatThrownBy(() -> new UsuarioAutenticado(UUID.randomUUID(), "a@b.com", RolSistema.EMPLEADO, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ownerOClienteConNegocioIdEsInvalido() {
        assertThatThrownBy(() -> new UsuarioAutenticado(UUID.randomUUID(), "a@b.com", RolSistema.CLIENTE,
                UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UsuarioAutenticado(UUID.randomUUID(), "a@b.com", RolSistema.OWNER,
                UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void principalExponeRolComoAuthorityYNombreComoId() {
        UUID id = UUID.randomUUID();
        UsuarioAutenticado cliente = new UsuarioAutenticado(id, "c@d.com", RolSistema.CLIENTE, null);

        assertThat(cliente.authorities()).extracting(Object::toString).containsExactly("ROLE_CLIENTE");
        assertThat(cliente.getName()).isEqualTo(id.toString());
        assertThat(cliente.tieneRol(RolSistema.CLIENTE)).isTrue();
        assertThat(cliente.tieneRol(RolSistema.ADMIN)).isFalse();
    }
}
