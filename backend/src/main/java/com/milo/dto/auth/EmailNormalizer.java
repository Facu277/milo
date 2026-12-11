package com.milo.dto.auth;

import java.util.Locale;

/** Normalización única de emails: sin espacios en los extremos y en minúsculas. */
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalizar(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
