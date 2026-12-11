package com.milo.dto.cliente;

import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Cliente de la cartera con su historial de turnos SOLO en el negocio del ADMIN. */
public record ClienteCarteraDetalleResponse(
        ClienteCarteraResponse cliente,
        List<TurnoHistorial> historial) {

    public record TurnoHistorial(
            UUID turnoId,
            String codigoReserva,
            LocalDate fecha,
            LocalTime horaInicio,
            LocalTime horaFin,
            UUID servicioId,
            String servicioNombre,
            UUID empleadoId,
            String empleadoNombre,
            EstadoTurno estado,
            BigDecimal montoArs,
            MetodoPago metodoPago,
            CanceladoPor canceladoPor,
            String motivoCancelacion,
            boolean reembolsado) {
    }
}
