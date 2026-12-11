package com.milo.exception;

import org.springframework.http.HttpStatus;

/**
 * 403. El usuario está autenticado pero no puede operar (cuenta inactiva, negocio
 * deshabilitado, rol sin permiso). Para recursos de otro tenant usar
 * {@link RecursoNoEncontradoException} (404), no esta.
 */
public class AccesoDenegadoException extends MiloException {

    public static final String CODIGO = "ACCESO_DENEGADO";

    public AccesoDenegadoException(String mensaje) {
        this(CODIGO, mensaje);
    }

    public AccesoDenegadoException(String codigo, String mensaje) {
        super(HttpStatus.FORBIDDEN, codigo, "Acceso denegado", mensaje);
    }
}
