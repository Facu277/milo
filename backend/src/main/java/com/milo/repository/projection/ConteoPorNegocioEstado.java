package com.milo.repository.projection;

import com.milo.domain.enums.EstadoTurno;
import java.util.UUID;

/** Proyección de un {@code count} de turnos agrupado por negocio y estado. */
public interface ConteoPorNegocioEstado {

    UUID getNegocioId();

    EstadoTurno getEstado();

    Long getTotal();
}
