package com.milo.exception;

import java.util.Objects;
import org.springframework.http.HttpStatus;

/**
 * Raíz de las excepciones de dominio de Milo.
 *
 * <p>Cada excepción lleva el {@link HttpStatus} con el que debe responder la API, un
 * {@code codigo} estable (pensado para que el frontend lo pueda interpretar sin parsear
 * mensajes) y un título legible. El {@link GlobalExceptionHandler} la traduce a
 * {@link org.springframework.http.ProblemDetail}.
 */
public abstract class MiloException extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;
    private final String titulo;

    protected MiloException(HttpStatus status, String codigo, String titulo, String mensaje) {
        super(mensaje);
        this.status = Objects.requireNonNull(status, "status");
        this.codigo = Objects.requireNonNull(codigo, "codigo");
        this.titulo = Objects.requireNonNull(titulo, "titulo");
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getTitulo() {
        return titulo;
    }
}
