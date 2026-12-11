package com.milo.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Clave compuesta de {@link ClienteNegocio}: (cliente_id, negocio_id).
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class ClienteNegocioId implements Serializable {

    @Column(name = "cliente_id", nullable = false)
    private UUID clienteId;

    @Column(name = "negocio_id", nullable = false)
    private UUID negocioId;

    public ClienteNegocioId(UUID clienteId, UUID negocioId) {
        this.clienteId = clienteId;
        this.negocioId = negocioId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ClienteNegocioId other)) {
            return false;
        }
        return Objects.equals(clienteId, other.clienteId) && Objects.equals(negocioId, other.negocioId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(clienteId, negocioId);
    }
}
