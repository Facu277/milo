package com.milo.exception;

import org.springframework.http.HttpStatus;

/**
 * 429. Se superó un límite de intentos: endpoint público por IP, logins fallidos por email u
 * operación sensible por usuario. El {@link GlobalExceptionHandler} agrega {@code Retry-After}.
 */
public class DemasiadosIntentosException extends MiloException {

    public static final String CODIGO = "DEMASIADOS_INTENTOS";

    private final long reintentarEnSegundos;

    public DemasiadosIntentosException(long reintentarEnSegundos) {
        super(HttpStatus.TOO_MANY_REQUESTS, CODIGO, "Demasiados intentos",
                "Superaste el límite de intentos. Probá de nuevo en " + reintentarEnSegundos + " segundos.");
        this.reintentarEnSegundos = reintentarEnSegundos;
    }

    public long getReintentarEnSegundos() {
        return reintentarEnSegundos;
    }
}
