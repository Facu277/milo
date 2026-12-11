package com.milo.support;

import static com.milo.support.SeedIds.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.milo.config.security.JwtService;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.enums.RolSistema;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Base de los tests HTTP: cadena de seguridad REAL (filtro JWT + reglas por URL +
 * {@code @PreAuthorize} + handlers 401/403) vía MockMvc, con tokens JWT firmados por el
 * {@link JwtService} de la aplicación para usuarios del seed. El filtro valida además la vigencia
 * de la cuenta contra PostgreSQL.
 *
 * <p>MockMvc corre en el hilo del test: con {@code @Transactional} cada request participa de la
 * transacción del test y todo se revierte al terminar.
 */
@Transactional
public abstract class ControllerIntegracionTestBase extends IntegracionTestBase {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JwtService jwtService;

    // ------------------------------------------------------------------
    // Tokens JWT reales de usuarios del seed
    // ------------------------------------------------------------------

    protected String tokenOwner() {
        return token(new UsuarioAutenticado(OWNER, EMAIL_OWNER, RolSistema.OWNER, null));
    }

    protected String tokenAdminBelgrano() {
        return token(new UsuarioAutenticado(LUCIA_ADMIN, EMAIL_LUCIA, RolSistema.ADMIN, NEGOCIO_BELGRANO));
    }

    protected String tokenAdminBarberia() {
        return token(new UsuarioAutenticado(DIEGO_ADMIN, EMAIL_DIEGO, RolSistema.ADMIN, NEGOCIO_BARBERIA));
    }

    protected String tokenAdminKinesio() {
        return token(new UsuarioAutenticado(VALERIA_ADMIN, EMAIL_VALERIA, RolSistema.ADMIN, NEGOCIO_KINESIO));
    }

    protected String tokenEmpleadoSofia() {
        return token(new UsuarioAutenticado(SOFIA_EMPLEADO, EMAIL_SOFIA, RolSistema.EMPLEADO, NEGOCIO_BELGRANO));
    }

    protected String tokenEmpleadoCamila() {
        return token(new UsuarioAutenticado(CAMILA_EMPLEADO, "camila@esteticabelgrano.com.ar", RolSistema.EMPLEADO,
                NEGOCIO_BELGRANO));
    }

    protected String tokenClienteJuan() {
        return token(new UsuarioAutenticado(JUAN_CLIENTE, EMAIL_JUAN, RolSistema.CLIENTE, null));
    }

    protected String tokenClienteFlor() {
        return token(new UsuarioAutenticado(FLOR_CLIENTE, EMAIL_FLOR, RolSistema.CLIENTE, null));
    }

    protected String tokenClienteTomas() {
        return token(new UsuarioAutenticado(TOMAS_CLIENTE, EMAIL_TOMAS, RolSistema.CLIENTE, null));
    }

    protected String token(UsuarioAutenticado usuario) {
        return jwtService.generarToken(usuario).token();
    }

    // ------------------------------------------------------------------
    // Requests
    // ------------------------------------------------------------------

    protected ResultActions ejecutar(MockHttpServletRequestBuilder request, String token) throws Exception {
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mockMvc.perform(request);
    }

    protected ResultActions ejecutarJson(MockHttpServletRequestBuilder request, String token, String json)
            throws Exception {
        return ejecutar(request.contentType(MediaType.APPLICATION_JSON).content(json), token);
    }

    // ------------------------------------------------------------------
    // Aserciones de ProblemDetail (RFC 9457)
    // ------------------------------------------------------------------

    protected static void esProblemDetail(ResultActions resultado, int status, String codigo) throws Exception {
        resultado.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    protected static void es401(ResultActions resultado) throws Exception {
        esProblemDetail(resultado, 401, "NO_AUTENTICADO");
    }

    protected static void es403(ResultActions resultado) throws Exception {
        esProblemDetail(resultado, 403, "ACCESO_DENEGADO");
    }

    /** 400 de Bean Validation con el detalle del campo inválido. */
    protected static void es400DeValidacion(ResultActions resultado, String campo) throws Exception {
        esProblemDetail(resultado, 400, "VALIDACION");
        resultado.andExpect(jsonPath("$.errores[?(@.campo == '" + campo + "')]").exists());
    }
}
