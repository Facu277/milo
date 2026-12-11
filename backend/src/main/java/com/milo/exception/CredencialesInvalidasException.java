package com.milo.exception;

import org.springframework.http.HttpStatus;

/**
 * 401 en el login. El mensaje es deliberadamente genérico: no distingue entre email
 * inexistente y contraseña incorrecta (evita enumeración de cuentas).
 */
public class CredencialesInvalidasException extends MiloException {

    public static final String CODIGO = "CREDENCIALES_INVALIDAS";
    public static final String MENSAJE = "Email o contraseña incorrectos.";

    public CredencialesInvalidasException() {
        super(HttpStatus.UNAUTHORIZED, CODIGO, "Credenciales inválidas", MENSAJE);
    }
}
