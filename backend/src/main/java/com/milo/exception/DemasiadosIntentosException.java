package com.milo.exception;

import org.springframework.http.HttpStatus;

/** 429. Se superó el límite de intentos de un endpoint público (login, registros). */
public class DemasiadosIntentosException extends MiloException {

    private final long reintentarEnSegundos;

    public DemasiadosIntentosException(long reintentarEnSegundos) {
        super(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_INTENTOS", "Demasiados intentos",
                "Superaste el límite de intentos. Probá de nuevo en " + reintentarEnSegundos + " segundos.");
        this.reintentarEnSegundos = reintentarEnSegundos;
    }

    public long getReintentarEnSegundos() {
        return reintentarEnSegundos;
    }
}
