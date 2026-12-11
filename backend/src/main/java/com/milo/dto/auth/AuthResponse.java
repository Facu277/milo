package com.milo.dto.auth;

import java.time.Instant;

/**
 * Respuesta de login y registro.
 *
 * @param token            JWT a enviar como {@code Authorization: Bearer <token>}
 * @param tipoToken        siempre {@code Bearer}
 * @param expiraEn         instante de expiración del token
 * @param expiraEnSegundos vigencia en segundos desde la emisión
 * @param usuario          datos básicos del usuario
 */
public record AuthResponse(
        String token,
        String tipoToken,
        Instant expiraEn,
        long expiraEnSegundos,
        UsuarioResponse usuario) {

    public static final String TIPO_BEARER = "Bearer";

    @Override
    public String toString() {
        return "AuthResponse[token=***, expiraEn=" + expiraEn + ", usuario=" + usuario + "]";
    }
}
