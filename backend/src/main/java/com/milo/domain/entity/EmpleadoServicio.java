package com.milo.domain.entity;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Habilitación de un usuario de negocio (EMPLEADO o ADMIN que presta) para
 * prestar un servicio. Tabla {@code empleado_servicio}.
 * <p>Las FKs compuestas (empleado_id, negocio_id) y (servicio_id, negocio_id)
 * garantizan a nivel BD que empleado, servicio y negocio sean del mismo tenant.
 * {@code UsuarioNegocio.especializacion} es solo una etiqueta descriptiva: esta
 * tabla es la que gobierna las asignaciones.
 */
@Entity
@Table(name = "empleado_servicio")
@Getter
@Setter
@NoArgsConstructor
public class EmpleadoServicio {

    @EmbeddedId
    private EmpleadoServicioId id = new EmpleadoServicioId();

    @MapsId("empleadoId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empleado_id", nullable = false)
    private UsuarioNegocio empleado;

    @MapsId("servicioId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "servicio_id", nullable = false)
    private Servicio servicio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    public EmpleadoServicio(UsuarioNegocio empleado, Servicio servicio, Negocio negocio) {
        this.id = new EmpleadoServicioId(empleado.getId(), servicio.getId());
        this.empleado = empleado;
        this.servicio = servicio;
        this.negocio = negocio;
    }
}
