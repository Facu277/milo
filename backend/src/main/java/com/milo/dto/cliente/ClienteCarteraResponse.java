package com.milo.dto.cliente;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Cliente de la cartera del negocio. Si el cliente ejerció la supresión ARCO
 * ({@code anonimizado = true}) no se exponen email, teléfono ni notas.
 *
 * @param totalTurnos turnos reales en este negocio (sin checkouts pendientes ni expirados)
 * @param ultimoTurno fecha del turno más reciente en este negocio
 */
public record ClienteCarteraResponse(
        UUID clienteId,
        String nombreCompleto,
        String email,
        String telefono,
        boolean anonimizado,
        OffsetDateTime primerTurnoAt,
        long totalTurnos,
        LocalDate ultimoTurno,
        String notasInternas) {
}
