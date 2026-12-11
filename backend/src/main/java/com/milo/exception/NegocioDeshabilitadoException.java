package com.milo.exception;

/**
 * 403. El negocio está {@code DESHABILITADO}: su ADMIN/EMPLEADO no tiene acceso operativo
 * y no se aceptan nuevas reservas (docs/01 §1).
 */
public class NegocioDeshabilitadoException extends AccesoDenegadoException {

    public static final String CODIGO = "NEGOCIO_DESHABILITADO";

    public NegocioDeshabilitadoException(String nombreNegocio) {
        super(CODIGO, "El negocio \"" + nombreNegocio + "\" se encuentra deshabilitado por la plataforma Milo. "
                + "Contactá al soporte de Milo para su reactivación.");
    }
}
