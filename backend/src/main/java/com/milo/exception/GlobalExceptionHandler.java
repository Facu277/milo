package com.milo.exception;

import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Traduce todas las excepciones de la API a {@link ProblemDetail} (RFC 9457,
 * {@code application/problem+json}).
 *
 * <p>Propiedades extra en cada respuesta: {@code codigo} (estable, para el frontend),
 * {@code timestamp} y, en errores de validación, {@code errores} con el detalle por campo.
 *
 * <p>También lo usan el {@code AuthenticationEntryPoint} y el {@code AccessDeniedHandler}
 * de Spring Security (vía {@code HandlerExceptionResolver}), así los 401/403 que se
 * generan en la cadena de filtros tienen el mismo formato.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    static final String PROP_CODIGO = "codigo";
    static final String PROP_TIMESTAMP = "timestamp";
    static final String PROP_ERRORES = "errores";

    static final String CODIGO_VALIDACION = "VALIDACION";
    static final String CODIGO_CUERPO_INVALIDO = "CUERPO_INVALIDO";
    static final String CODIGO_NO_AUTENTICADO = "NO_AUTENTICADO";
    static final String CODIGO_CONFLICTO_INTEGRIDAD = "CONFLICTO_INTEGRIDAD";
    static final String CODIGO_ERROR_INTERNO = "ERROR_INTERNO";

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    /** Detalle de un error de validación de un campo. */
    public record ErrorCampo(String campo, String mensaje) {
    }

    // ------------------------------------------------------------------
    // Excepciones de dominio
    // ------------------------------------------------------------------

    @ExceptionHandler(MiloException.class)
    public ResponseEntity<ProblemDetail> handleMiloException(MiloException ex) {
        if (ex.getStatus().is5xxServerError()) {
            log.error("Error de dominio {}", ex.getCodigo(), ex);
        } else {
            log.debug("Excepción de dominio {} ({}): {}", ex.getCodigo(), ex.getStatus().value(), ex.getMessage());
        }
        ProblemDetail pd = problema(ex.getStatus(), ex.getTitulo(), ex.getMessage(), ex.getCodigo());
        ResponseEntity.BodyBuilder respuesta = ResponseEntity.status(ex.getStatus());
        if (ex instanceof DemasiadosIntentosException demasiados) {
            // 429 del filtro de intentos o del login por email: RFC 9110 §10.2.3.
            respuesta.header(HttpHeaders.RETRY_AFTER, Long.toString(demasiados.getReintentarEnSegundos()));
        }
        return respuesta.body(pd);
    }

    // ------------------------------------------------------------------
    // Seguridad (cadena de filtros y @PreAuthorize)
    // ------------------------------------------------------------------

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
        ProblemDetail pd = problema(HttpStatus.UNAUTHORIZED, "No autenticado",
                "Se requiere iniciar sesión para acceder a este recurso.", CODIGO_NO_AUTENTICADO);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(pd);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        ProblemDetail pd = problema(HttpStatus.FORBIDDEN, "Acceso denegado",
                "No tenés permisos para realizar esta operación.", AccesoDenegadoException.CODIGO);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(pd);
    }

    // ------------------------------------------------------------------
    // Persistencia
    // ------------------------------------------------------------------

    /**
     * Red de seguridad para violaciones de constraints no traducidas por el servicio.
     * No se expone el mensaje de la BD (podría filtrar nombres de tablas o datos) y tampoco se
     * loguea: el detalle de PostgreSQL incluye los valores en conflicto (p. ej.
     * {@code Key (lower(email))=(...)}), que pueden ser datos personales (Ley 25.326). Solo se
     * registra el SQLSTATE y el tipo de la causa.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrity(DataIntegrityViolationException ex) {
        Throwable causa = ex.getMostSpecificCause();
        log.warn("Violación de integridad no traducida sqlState={} causa={}", sqlState(ex),
                causa != null ? causa.getClass().getSimpleName() : null);
        ProblemDetail pd = problema(HttpStatus.CONFLICT, "Conflicto con el estado actual",
                "La operación entra en conflicto con datos existentes.", CODIGO_CONFLICTO_INTEGRIDAD);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(pd);
    }

    // ------------------------------------------------------------------
    // Fallback
    // ------------------------------------------------------------------

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleInesperada(Exception ex) {
        log.error("Error inesperado", ex);
        ProblemDetail pd = problema(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno",
                "Ocurrió un error inesperado. Intentá nuevamente más tarde.", CODIGO_ERROR_INTERNO);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(pd);
    }

    // ------------------------------------------------------------------
    // Errores de Spring MVC (sobrescritos para mensajes en español)
    // ------------------------------------------------------------------

    /** Bean Validation sobre {@code @Valid @RequestBody}: 400 con detalle por campo. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ErrorCampo> errores = new ArrayList<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(fe -> errores.add(new ErrorCampo(fe.getField(), mensajeDe(fe))));
        ex.getBindingResult().getGlobalErrors()
                .forEach(ge -> errores.add(new ErrorCampo(ge.getObjectName(), mensajeDe(ge))));
        return validacion(ex, errores, headers, request);
    }

    /** Bean Validation sobre parámetros ({@code @PathVariable}, {@code @RequestParam}...). */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ErrorCampo> errores = new ArrayList<>();
        ex.getParameterValidationResults().forEach(resultado -> {
            String parametro = resultado.getMethodParameter().getParameterName();
            resultado.getResolvableErrors().forEach(err -> errores.add(new ErrorCampo(
                    err instanceof FieldError fe ? fe.getField() : parametro, mensajeDe(err))));
        });
        return validacion(ex, errores, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail pd = problema(HttpStatus.BAD_REQUEST, "Solicitud inválida",
                "El cuerpo de la solicitud es inválido o está mal formado.", CODIGO_CUERPO_INVALIDO);
        return handleExceptionInternal(ex, pd, headers, HttpStatus.BAD_REQUEST, request);
    }

    /**
     * Punto común de todas las respuestas generadas por {@link ResponseEntityExceptionHandler}:
     * agrega {@code codigo} y {@code timestamp} a los ProblemDetail por defecto de Spring
     * (405, 415, 404 de recurso inexistente, etc.).
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        // Con body == null, super arma el ProblemDetail a partir del ErrorResponse: se completa después.
        ResponseEntity<Object> respuesta = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (respuesta != null && respuesta.getBody() instanceof ProblemDetail pd) {
            completar(pd, null);
        }
        return respuesta;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private ResponseEntity<Object> validacion(Exception ex, List<ErrorCampo> errores, HttpHeaders headers,
            WebRequest request) {
        ProblemDetail pd = problema(HttpStatus.BAD_REQUEST, "Datos inválidos",
                "La solicitud contiene datos inválidos.", CODIGO_VALIDACION);
        pd.setProperty(PROP_ERRORES, errores);
        return handleExceptionInternal(ex, pd, headers, HttpStatus.BAD_REQUEST, request);
    }

    private ProblemDetail problema(HttpStatusCode status, String titulo, String detalle, String codigo) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detalle);
        pd.setTitle(titulo);
        completar(pd, codigo);
        return pd;
    }

    private void completar(ProblemDetail pd, String codigo) {
        if (pd.getProperties() == null || !pd.getProperties().containsKey(PROP_CODIGO)) {
            pd.setProperty(PROP_CODIGO, codigo != null ? codigo : codigoPorDefecto(pd.getStatus()));
        }
        if (pd.getProperties() == null || !pd.getProperties().containsKey(PROP_TIMESTAMP)) {
            pd.setProperty(PROP_TIMESTAMP, OffsetDateTime.now(clock));
        }
    }

    /** Primer SQLSTATE de la cadena de causas, o {@code null}. */
    static String sqlState(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return null;
    }

    private static String codigoPorDefecto(int status) {
        HttpStatus resuelto = HttpStatus.resolve(status);
        return resuelto != null ? resuelto.name() : "HTTP_" + status;
    }

    private static String mensajeDe(MessageSourceResolvable error) {
        return error.getDefaultMessage() != null ? error.getDefaultMessage() : "Valor inválido";
    }
}
