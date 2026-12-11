package com.milo.dto.turno;

import com.milo.domain.enums.MetodoPago;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Alta manual de un turno por el ADMIN para un cliente de su cartera. Nace {@code CONFIRMADO}
 * con el medio de pago con el que el negocio ya cobró (en el local o por transferencia).
 * {@code empleadoId} opcional: {@code null} = cualquier prestador libre.
 */
public record TurnoManualRequest(
        @NotNull(message = "El cliente es obligatorio.")
        UUID clienteId,

        @NotNull(message = "El servicio es obligatorio.")
        UUID servicioId,

        UUID empleadoId,

        @NotNull(message = "La fecha es obligatoria (yyyy-MM-dd).")
        LocalDate fecha,

        @NotNull(message = "La hora de inicio es obligatoria (HH:mm).")
        LocalTime horaInicio,

        @NotNull(message = "El medio de pago es obligatorio (MERCADO_PAGO o TRANSFERENCIA).")
        MetodoPago metodoPago) {
}
