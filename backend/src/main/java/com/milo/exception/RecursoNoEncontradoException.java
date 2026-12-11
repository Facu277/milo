package com.milo.exception;

import org.springframework.http.HttpStatus;

/**
 * 404. También se usa para recursos de OTRO negocio (multi-tenant): no se revela su existencia.
 */
public class RecursoNoEncontradoException extends MiloException {

    public static final String CODIGO = "RECURSO_NO_ENCONTRADO";

    public RecursoNoEncontradoException(String mensaje) {
        this(CODIGO, mensaje);
    }

    public RecursoNoEncontradoException(String codigo, String mensaje) {
        super(HttpStatus.NOT_FOUND, codigo, "Recurso no encontrado", mensaje);
    }
}
