package com.milo.repository.projection;

import com.milo.domain.enums.EstadoTurno;

/** Proyección de un {@code count} de turnos agrupado por estado. */
public interface ConteoPorEstado {

    EstadoTurno getEstado();

    Long getTotal();
}
