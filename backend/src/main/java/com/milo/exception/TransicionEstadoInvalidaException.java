package com.milo.exception;

import com.milo.domain.enums.EstadoTurno;

/**
 * 422. Cambio de estado del turno no permitido por la máquina de estados
 * ({@link EstadoTurno#puedeTransicionarA(EstadoTurno)}).
 */
public class TransicionEstadoInvalidaException extends ReglaNegocioException {

    public static final String CODIGO = "TRANSICION_ESTADO_INVALIDA";

    private final EstadoTurno origen;
    private final EstadoTurno destino;

    public TransicionEstadoInvalidaException(EstadoTurno origen, EstadoTurno destino) {
        super(CODIGO, "No se puede pasar un turno de " + origen + " a " + destino + ".");
        this.origen = origen;
        this.destino = destino;
    }

    public EstadoTurno getOrigen() {
        return origen;
    }

    public EstadoTurno getDestino() {
        return destino;
    }
}
