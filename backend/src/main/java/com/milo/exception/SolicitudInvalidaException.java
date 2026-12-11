package com.milo.exception;

import org.springframework.http.HttpStatus;

/**
 * 400. Datos de entrada inválidos detectados en la capa de servicio (complementa a Bean
 * Validation, que actúa en el controller).
 */
public class SolicitudInvalidaException extends MiloException {

    public SolicitudInvalidaException(String codigo, String mensaje) {
        super(HttpStatus.BAD_REQUEST, codigo, "Solicitud inválida", mensaje);
    }
}
