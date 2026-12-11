package com.milo.exception;

/**
 * 422. Política asimétrica de 48 hs (docs/03 §2): el cliente solo puede reprogramar sin costo
 * si faltan al menos 48 horas para el inicio del turno.
 */
public class PoliticaReprogramacionException extends ReglaNegocioException {

    public static final String CODIGO = "REPROGRAMACION_FUERA_DE_PLAZO";

    public PoliticaReprogramacionException(int horas) {
        super(CODIGO, "Solo podés reprogramar sin costo hasta " + horas + " horas antes del turno. "
                + "Todavía podés cancelarlo, pero sin devolución del dinero abonado.");
    }
}
