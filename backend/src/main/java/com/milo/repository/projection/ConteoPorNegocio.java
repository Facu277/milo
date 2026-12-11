package com.milo.repository.projection;

import java.util.UUID;

/** Proyección de un {@code count} agrupado por negocio. */
public interface ConteoPorNegocio {

    UUID getNegocioId();

    Long getTotal();
}
