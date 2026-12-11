package com.milo.service;

/** Normalización de textos libres recibidos en los requests. */
public final class Textos {

    private Textos() {
    }

    /** {@code trim}; cadena vacía o solo espacios se guarda como {@code null}. */
    public static String limpiar(String valor) {
        if (valor == null) {
            return null;
        }
        String recortado = valor.trim();
        return recortado.isEmpty() ? null : recortado;
    }
}
