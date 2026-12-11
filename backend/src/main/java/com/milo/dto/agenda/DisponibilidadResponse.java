package com.milo.dto.agenda;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Slots libres de un servicio en una fecha, ordenados por hora y empleado. */
public record DisponibilidadResponse(
        UUID negocioId,
        UUID servicioId,
        String servicioNombre,
        LocalDate fecha,
        List<SlotDisponibleResponse> slots) {
}
