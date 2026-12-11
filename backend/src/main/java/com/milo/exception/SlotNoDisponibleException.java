package com.milo.exception;

/**
 * 409. El horario elegido ya no está libre: lo detectó la validación previa (AgendaService)
 * o el motor de BD ({@code uk_turnos_slot_activo} / {@code ex_turnos_sin_solapamiento}).
 */
public class SlotNoDisponibleException extends ConflictoException {

    public static final String CODIGO = "SLOT_NO_DISPONIBLE";
    public static final String MENSAJE =
            "El horario elegido ya no está disponible. Elegí otro horario libre.";

    public SlotNoDisponibleException() {
        super(CODIGO, MENSAJE);
    }

    public SlotNoDisponibleException(String mensaje) {
        super(CODIGO, mensaje);
    }
}
