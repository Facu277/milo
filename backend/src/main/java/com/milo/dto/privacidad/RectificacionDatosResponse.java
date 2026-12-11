package com.milo.dto.privacidad;

import com.milo.dto.auth.AuthResponse;
import java.util.List;

/**
 * Resultado de la rectificación.
 *
 * @param datos            datos personales ya actualizados
 * @param camposModificados campos que efectivamente cambiaron ({@code nombreCompleto},
 *                          {@code telefono}, {@code email})
 * @param emailModificado  {@code true} si cambió el email: el token anterior deja de ser válido
 * @param nuevaSesion      token nuevo emitido con el email actualizado (solo si
 *                         {@code emailModificado}; si no, {@code null})
 */
public record RectificacionDatosResponse(
        DatosPersonalesResponse datos,
        List<String> camposModificados,
        boolean emailModificado,
        AuthResponse nuevaSesion) {
}
