package com.milo.dto.privacidad;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Datos personales del titular (cliente autenticado). Nunca incluye {@code passwordHash}.
 *
 * <p>{@link #toString()} enmascara email, teléfono y DNI para que no terminen en logs.
 *
 * @param fechaConsentimiento momento en que aceptó la Política de Privacidad (Ley 25.326 art. 5)
 * @param fechaAlta           alta de la cuenta
 */
public record DatosPersonalesResponse(
        UUID id,
        String nombreCompleto,
        String email,
        String telefono,
        String dni,
        boolean aceptoLey25326,
        OffsetDateTime fechaConsentimiento,
        OffsetDateTime fechaAlta) {

    @Override
    public String toString() {
        return "DatosPersonalesResponse[id=" + id + ", email=***, telefono=***, dni=***]";
    }
}
