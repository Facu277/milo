package com.milo.repository.projection;

import java.time.LocalDate;
import java.util.UUID;

/** Resumen de turnos de un cliente dentro de un negocio (cartera del ADMIN). */
public interface ResumenTurnosCliente {

    UUID getClienteId();

    Long getTotalTurnos();

    LocalDate getUltimoTurno();
}
