package com.milo.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * Cliente final. Entidad GLOBAL (sin negocio): la cartera por negocio vive en
 * {@link ClienteNegocio}. Ley 25.326: la BD exige {@code aceptoLey25326 = true} y
 * {@code fechaConsentimiento} no nula; la supresión ARCO se hace anonimizando.
 */
@Entity
@Table(name = "clientes")
@Getter
@Setter
@NoArgsConstructor
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "nombre_completo", nullable = false, length = 150)
    private String nombreCompleto;

    @Column(name = "telefono", nullable = false, length = 30)
    private String telefono;

    @Column(name = "email", nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "dni", length = 20)
    private String dni;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "acepto_ley_25326", nullable = false)
    private boolean aceptoLey25326;

    @Column(name = "fecha_consentimiento", nullable = false)
    private OffsetDateTime fechaConsentimiento;

    @Column(name = "anonimizado", nullable = false)
    private boolean anonimizado = false;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
