package com.milo.repository.projection;

import java.math.BigDecimal;
import java.util.UUID;

/** Proyección de una suma de montos ARS agrupada por negocio. */
public interface MontoPorNegocio {

    UUID getNegocioId();

    BigDecimal getTotal();
}
