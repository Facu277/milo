package com.milo.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Servicio ofrecido por un negocio. Tabla {@code servicios}.
 * {@code duracionMinutos} es obligatorio cuando el negocio tiene
 * {@code duracionDefinidaPorAdmin = true} (validación en ServicioService).
 */
@Entity
@Table(name = "servicios")
@Getter
@Setter
@NoArgsConstructor
public class Servicio {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    @Column(name = "nombre", nullable = false, length = 150)
    private String nombre;

    @Column(name = "descripcion")
    private String descripcion;

    @Column(name = "especializacion", length = 150)
    private String especializacion;

    @Column(name = "monto_ars", nullable = false, precision = 12, scale = 2)
    private BigDecimal montoArs;

    @Column(name = "duracion_minutos")
    private Integer duracionMinutos;

    @Column(name = "activo", nullable = false)
    private boolean activo = true;
}
