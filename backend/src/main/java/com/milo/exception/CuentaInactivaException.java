package com.milo.exception;

/**
 * 403. El usuario del negocio (ADMIN/EMPLEADO) fue dado de baja ({@code activo = false}).
 */
public class CuentaInactivaException extends AccesoDenegadoException {

    public static final String CODIGO = "CUENTA_INACTIVA";

    public CuentaInactivaException() {
        super(CODIGO, "Tu cuenta se encuentra inactiva. Contactá al administrador del negocio.");
    }
}
