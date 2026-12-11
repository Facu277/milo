package com.milo.dto.comun;

/** Expresiones regulares compartidas por los DTOs (Bean Validation). */
public final class Patrones {

    /** Teléfono opcional: vacío o dígitos, espacios, guiones, paréntesis y un '+' inicial. */
    public static final String TELEFONO_OPCIONAL = "^(\\+?[0-9 ()-]{6,30})?$";
    public static final String MSG_TELEFONO =
            "El teléfono solo admite dígitos, espacios, guiones, paréntesis y un '+' inicial (6 a 30 caracteres).";

    /** CBU opcional: vacío o exactamente 22 dígitos (igual que ck_negocios_cbu). */
    public static final String CBU_OPCIONAL = "^([0-9]{22})?$";
    public static final String MSG_CBU = "El CBU debe tener exactamente 22 dígitos, sin espacios ni guiones.";

    /**
     * DNI opcional: vacío o 7 u 8 dígitos sin puntos. Lo comparten el registro de cliente y la
     * rectificación ARCO para que un DNI rectificado cumpla exactamente la misma regla que uno
     * informado en el alta.
     */
    public static final String DNI_OPCIONAL = "^([0-9]{7,8})?$";
    public static final String MSG_DNI = "El DNI debe tener 7 u 8 dígitos, sin puntos.";

    private Patrones() {
    }
}
