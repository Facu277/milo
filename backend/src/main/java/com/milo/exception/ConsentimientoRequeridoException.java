package com.milo.exception;

/**
 * 400. Ley 25.326 art. 5: no se admite un registro sin consentimiento expreso
 * ({@code aceptoLey25326 = true}). Defensa en la capa de servicio, además del
 * {@code @AssertTrue} del DTO.
 */
public class ConsentimientoRequeridoException extends SolicitudInvalidaException {

    public static final String CODIGO = "CONSENTIMIENTO_LEY_25326_REQUERIDO";
    public static final String MENSAJE =
            "Debés aceptar la Política de Privacidad (Ley 25.326) para registrarte.";

    public ConsentimientoRequeridoException() {
        super(CODIGO, MENSAJE);
    }
}
