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
 * Clave compuesta de {@link EmpleadoServicio}: (empleado_id, servicio_id).
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class EmpleadoServicioId implements Serializable {

    @Column(name = "empleado_id", nullable = false)
    private UUID empleadoId;

    @Column(name = "servicio_id", nullable = false)
    private UUID servicioId;

    public EmpleadoServicioId(UUID empleadoId, UUID servicioId) {
        this.empleadoId = empleadoId;
        this.servicioId = servicioId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof EmpleadoServicioId other)) {
            return false;
        }
        return Objects.equals(empleadoId, other.empleadoId) && Objects.equals(servicioId, other.servicioId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(empleadoId, servicioId);
    }
}
