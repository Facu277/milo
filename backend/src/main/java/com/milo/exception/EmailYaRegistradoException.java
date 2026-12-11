package com.milo.exception;

/**
 * 409. El email ya pertenece a una cuenta (owners, usuarios_negocio o clientes).
 */
public class EmailYaRegistradoException extends ConflictoException {

    public static final String CODIGO = "EMAIL_YA_REGISTRADO";

    public EmailYaRegistradoException() {
        super(CODIGO, "Ya existe una cuenta registrada con ese email.");
    }
}
