package com.milo.exception;

import org.springframework.http.HttpStatus;

/**
 * 401. JWT ausente, mal formado, con firma inválida, expirado o que ya no corresponde a
 * una cuenta vigente.
 */
public class TokenInvalidoException extends MiloException {

    public static final String CODIGO = "TOKEN_INVALIDO";
    public static final String CODIGO_EXPIRADO = "TOKEN_EXPIRADO";

    public TokenInvalidoException(String mensaje) {
        this(CODIGO, mensaje);
    }

    public TokenInvalidoException(String codigo, String mensaje) {
        super(HttpStatus.UNAUTHORIZED, codigo, "No autenticado", mensaje);
    }

    public static TokenInvalidoException expirado() {
        return new TokenInvalidoException(CODIGO_EXPIRADO, "La sesión expiró. Iniciá sesión nuevamente.");
    }

    public static TokenInvalidoException sesionNoVigente() {
        return new TokenInvalidoException("La sesión ya no es válida. Iniciá sesión nuevamente.");
    }
}
