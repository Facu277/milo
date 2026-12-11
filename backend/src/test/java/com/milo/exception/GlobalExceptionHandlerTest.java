package com.milo.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;

/** Instancia directa del handler (sin contexto Spring) con Clock fijo. */
class GlobalExceptionHandlerTest {

    private static final Instant AHORA = Instant.parse("2026-12-10T13:00:00Z");
    private static final Clock CLOCK = Clock.fixed(AHORA, ZoneId.of("America/Argentina/Buenos_Aires"));

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(CLOCK);
    private final WebRequest webRequest = new ServletWebRequest(new MockHttpServletRequest(),
            new MockHttpServletResponse());

    private static void assertProblema(ResponseEntity<?> resp, HttpStatus status, String codigo) {
        assertThat(resp.getStatusCode()).isEqualTo(status);
        assertThat(resp.getBody()).isInstanceOf(ProblemDetail.class);
        ProblemDetail pd = (ProblemDetail) resp.getBody();
        assertThat(pd.getStatus()).isEqualTo(status.value());
        assertThat(pd.getProperties())
                .containsEntry(GlobalExceptionHandler.PROP_CODIGO, codigo)
                .containsEntry(GlobalExceptionHandler.PROP_TIMESTAMP, OffsetDateTime.now(CLOCK));
    }

    static Stream<Arguments> excepcionesDeDominio() {
        return Stream.of(
                Arguments.of(new CredencialesInvalidasException(), HttpStatus.UNAUTHORIZED,
                        CredencialesInvalidasException.CODIGO),
                Arguments.of(TokenInvalidoException.expirado(), HttpStatus.UNAUTHORIZED,
                        TokenInvalidoException.CODIGO_EXPIRADO),
                Arguments.of(new NegocioDeshabilitadoException("Estética Belgrano"), HttpStatus.FORBIDDEN,
                        NegocioDeshabilitadoException.CODIGO),
                Arguments.of(new CuentaInactivaException(), HttpStatus.FORBIDDEN, CuentaInactivaException.CODIGO),
                Arguments.of(new EmailYaRegistradoException(), HttpStatus.CONFLICT, EmailYaRegistradoException.CODIGO),
                Arguments.of(new ConsentimientoRequeridoException(), HttpStatus.BAD_REQUEST,
                        ConsentimientoRequeridoException.CODIGO),
                Arguments.of(new RecursoNoEncontradoException("x"), HttpStatus.NOT_FOUND,
                        RecursoNoEncontradoException.CODIGO),
                Arguments.of(new ReglaNegocioException("REGLA_48_HS", "x"), HttpStatus.UNPROCESSABLE_CONTENT,
                        "REGLA_48_HS"),
                Arguments.of(new PasswordActualIncorrectaException(), HttpStatus.FORBIDDEN,
                        PasswordActualIncorrectaException.CODIGO),
                Arguments.of(new DemasiadosIntentosException(30), HttpStatus.TOO_MANY_REQUESTS,
                        DemasiadosIntentosException.CODIGO));
    }

    @Test
    void elDemasiadosIntentosAgregaRetryAfter() {
        ResponseEntity<ProblemDetail> resp = handler.handleMiloException(new DemasiadosIntentosException(37));

        assertProblema(resp, HttpStatus.TOO_MANY_REQUESTS, DemasiadosIntentosException.CODIGO);
        assertThat(resp.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("37");
    }

    @Test
    void otrasExcepcionesDeDominioNoLlevanRetryAfter() {
        ResponseEntity<ProblemDetail> resp = handler.handleMiloException(new PasswordActualIncorrectaException());

        assertThat(resp.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isNull();
    }

    @ParameterizedTest
    @MethodSource("excepcionesDeDominio")
    void traduceExcepcionesDeDominioAProblemDetailConStatusYCodigo(MiloException ex, HttpStatus status,
            String codigo) {
        ResponseEntity<ProblemDetail> resp = handler.handleMiloException(ex);

        assertProblema(resp, status, codigo);
        assertThat(resp.getBody().getTitle()).isEqualTo(ex.getTitulo());
        assertThat(resp.getBody().getDetail()).isEqualTo(ex.getMessage());
    }

    @Test
    void credencialesInvalidasUsaMensajeGenerico() {
        ProblemDetail pd = handler.handleMiloException(new CredencialesInvalidasException()).getBody();

        assertThat(pd.getDetail()).isEqualTo("Email o contraseña incorrectos.");
    }

    @Test
    void excepcionDeDominio5xxSeTraduceIgual() {
        MiloException interna = new MiloException(HttpStatus.SERVICE_UNAVAILABLE, "X", "Titulo", "detalle") { };

        assertProblema(handler.handleMiloException(interna), HttpStatus.SERVICE_UNAVAILABLE, "X");
    }

    @Test
    void authenticationExceptionDevuelve401NoAutenticado() {
        assertProblema(handler.handleAuthentication(new BadCredentialsException("x")), HttpStatus.UNAUTHORIZED,
                GlobalExceptionHandler.CODIGO_NO_AUTENTICADO);
    }

    @Test
    void accessDeniedDevuelve403AccesoDenegado() {
        assertProblema(handler.handleAccessDenied(new AccessDeniedException("x")), HttpStatus.FORBIDDEN,
                AccesoDenegadoException.CODIGO);
    }

    @Test
    void integridadNoTraducidaDevuelve409SinFiltrarMensajeDeLaBase() {
        ResponseEntity<ProblemDetail> resp = handler.handleDataIntegrity(
                new DataIntegrityViolationException("duplicate key value violates unique constraint uk_clientes_email"));

        assertProblema(resp, HttpStatus.CONFLICT, GlobalExceptionHandler.CODIGO_CONFLICTO_INTEGRIDAD);
        assertThat(resp.getBody().getDetail()).doesNotContain("uk_clientes_email");
    }

    @Test
    void excepcionInesperadaDevuelve500SinFiltrarDetalle() {
        ResponseEntity<ProblemDetail> resp = handler.handleInesperada(new IllegalStateException("password=1234"));

        assertProblema(resp, HttpStatus.INTERNAL_SERVER_ERROR, GlobalExceptionHandler.CODIGO_ERROR_INTERNO);
        assertThat(resp.getBody().getDetail()).doesNotContain("1234");
    }

    // ------------------------------------------------------------------
    // Errores de Spring MVC
    // ------------------------------------------------------------------

    @SuppressWarnings("unused")
    private void metodoFicticio(Object body) {
    }

    @Test
    void validacionDeBodyDevuelve400ConDetallePorCampo() throws Exception {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "loginRequest");
        binding.addError(new FieldError("loginRequest", "email", "El email es obligatorio."));
        binding.addError(new FieldError("loginRequest", "password", null, false, null, null, null));
        binding.reject("global", "Error global.");
        MethodParameter parametro = new MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("metodoFicticio", Object.class), 0);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parametro, binding);

        ResponseEntity<Object> resp = handler.handleMethodArgumentNotValid(ex, new HttpHeaders(),
                HttpStatus.BAD_REQUEST, webRequest);

        assertProblema(resp, HttpStatus.BAD_REQUEST, GlobalExceptionHandler.CODIGO_VALIDACION);
        ProblemDetail pd = (ProblemDetail) resp.getBody();
        assertThat(pd.getProperties().get(GlobalExceptionHandler.PROP_ERRORES)).isEqualTo(List.of(
                new GlobalExceptionHandler.ErrorCampo("email", "El email es obligatorio."),
                new GlobalExceptionHandler.ErrorCampo("password", "Valor inválido"),
                new GlobalExceptionHandler.ErrorCampo("loginRequest", "Error global.")));
    }

    @Test
    void cuerpoIlegibleDevuelve400CuerpoInvalido() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("JSON roto",
                new MockHttpInputMessage(new byte[0]));

        ResponseEntity<Object> resp = handler.handleHttpMessageNotReadable(ex, new HttpHeaders(),
                HttpStatus.BAD_REQUEST, webRequest);

        assertProblema(resp, HttpStatus.BAD_REQUEST, GlobalExceptionHandler.CODIGO_CUERPO_INVALIDO);
    }

    @Test
    void erroresEstandarDeSpringRecibenCodigoPorDefectoYTimestamp() throws Exception {
        ResponseEntity<Object> resp = handler.handleException(
                new HttpRequestMethodNotSupportedException("PATCH"), webRequest);

        assertProblema(resp, HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED");
    }
}
