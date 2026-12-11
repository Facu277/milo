package com.milo.exception;

import org.springframework.http.HttpStatus;

/**
 * 409. La operación choca con el estado actual de los datos (email ya registrado,
 * slot ocupado, recordatorio duplicado...). {@code SlotNoDisponibleException} la extenderá.
 */
public class ConflictoException extends MiloException {

    public ConflictoException(String codigo, String mensaje) {
        super(HttpStatus.CONFLICT, codigo, "Conflicto con el estado actual", mensaje);
    }
}
