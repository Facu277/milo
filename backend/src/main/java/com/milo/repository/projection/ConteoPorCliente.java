package com.milo.repository.projection;

import java.util.UUID;

/** Proyección de un {@code count} de turnos agrupado por cliente. */
public interface ConteoPorCliente {

    UUID getClienteId();

    Long getTotal();
}
