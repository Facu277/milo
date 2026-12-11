package com.milo.exception;

/**
 * 422. Se intentó pagar un turno {@code PENDIENTE_PAGO} cuyo bloqueo de 15 minutos ya venció
 * ({@code bloqueoExpiraEn < now}). El horario pudo haber sido tomado por otro cliente.
 */
public class BloqueoExpiradoException extends ReglaNegocioException {

    public static final String CODIGO = "BLOQUEO_EXPIRADO";

    public BloqueoExpiradoException() {
        super(CODIGO, "El tiempo para completar el pago (15 minutos) venció y el horario fue liberado. "
                + "Iniciá una nueva reserva.");
    }
}
