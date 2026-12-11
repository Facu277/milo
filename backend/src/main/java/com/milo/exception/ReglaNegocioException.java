package com.milo.exception;

import org.springframework.http.HttpStatus;

/**
 * 422. La solicitud es sintácticamente válida pero incumple una regla de negocio
 * (p. ej. reprogramación con menos de 48 hs, bloqueo de 15 min expirado, transición de
 * estado inválida). Las fases siguientes la extienden con excepciones específicas.
 */
public class ReglaNegocioException extends MiloException {

    public ReglaNegocioException(String codigo, String mensaje) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, codigo, "Regla de negocio incumplida", mensaje);
    }
}
