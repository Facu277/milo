package com.milo.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Vínculo cliente-negocio (cartera del ADMIN, Ley 25.326 arts. 4 y 10).
 * Tabla {@code cliente_negocio}. Se crea al confirmarse el primer turno del
 * cliente en ese negocio.
 */
@Entity
@Table(name = "cliente_negocio")
@Getter
@Setter
@NoArgsConstructor
public class ClienteNegocio {

    @EmbeddedId
    private ClienteNegocioId id = new ClienteNegocioId();

    @MapsId("clienteId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @MapsId("negocioId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    @Column(name = "notas_internas")
    private String notasInternas;

    @Column(name = "primer_turno_at", nullable = false)
    private OffsetDateTime primerTurnoAt;

    public ClienteNegocio(Cliente cliente, Negocio negocio, OffsetDateTime primerTurnoAt) {
        this.id = new ClienteNegocioId(cliente.getId(), negocio.getId());
        this.cliente = cliente;
        this.negocio = negocio;
        this.primerTurnoAt = primerTurnoAt;
    }
}
