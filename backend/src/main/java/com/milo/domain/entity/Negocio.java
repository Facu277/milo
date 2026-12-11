package com.milo.domain.entity;

import com.milo.domain.enums.EstadoNegocio;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

/**
 * Entidad raíz multi-tenant. Tabla {@code negocios}.
 * Si {@code estado = DESHABILITADO}, la BD exige {@code motivoSuspension} no vacío.
 */
@Entity
@Table(name = "negocios")
@Getter
@Setter
@NoArgsConstructor
public class Negocio {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "nombre", nullable = false, length = 150)
    private String nombre;

    @Column(name = "rubro", nullable = false, length = 150)
    private String rubro;

    @Column(name = "descripcion")
    private String descripcion;

    @Column(name = "direccion_local", nullable = false, length = 255)
    private String direccionLocal;

    @Column(name = "telefono", length = 30)
    private String telefono;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "cantidad_empleados", nullable = false)
    private Integer cantidadEmpleados = 1;

    @Column(name = "duracion_definida_por_admin", nullable = false)
    private boolean duracionDefinidaPorAdmin = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoNegocio estado = EstadoNegocio.HABILITADO;

    @Column(name = "motivo_suspension")
    private String motivoSuspension;

    @Column(name = "cbu_alias", length = 100)
    private String cbuAlias;

    @Column(name = "mp_public_key", length = 255)
    private String mpPublicKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
