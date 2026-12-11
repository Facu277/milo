package com.milo.exception;

import org.springframework.http.HttpStatus;

/**
 * 403. Reautenticación fallida en una operación sensible de una sesión válida (cambio de email o
 * supresión ARCO): la {@code passwordActual} no coincide con la de la cuenta.
 *
 * <p><b>Decisión — 403 y no 401:</b> el JWT sigue siendo válido. Un 401 le indicaría al cliente
 * HTTP (p. ej. el interceptor de Axios del frontend) que la sesión expiró y forzaría un logout por
 * un error de tipeo; además el 401 está reservado a "falta autenticarse" ({@code NO_AUTENTICADO},
 * {@code TOKEN_INVALIDO}) y al login ({@link CredencialesInvalidasException}). El código propio
 * permite al frontend mostrar el error junto al campo de contraseña. Los reintentos están
 * limitados por usuario ({@code milo.seguridad.limite-intentos.maximo-por-usuario}).
 */
public class PasswordActualIncorrectaException extends MiloException {

    public static final String CODIGO = "PASSWORD_ACTUAL_INCORRECTA";

    public PasswordActualIncorrectaException() {
        super(HttpStatus.FORBIDDEN, CODIGO, "Contraseña incorrecta",
                "La contraseña actual no es correcta.");
    }
}
