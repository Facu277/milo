package com.milo.domain.entity;

import com.milo.domain.enums.TipoNotificacion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Email simulado persistido para la bandeja del MVP. Tabla {@code notificaciones_simuladas}.
 * {@code accionesJson} se guarda como JSONB; se mapea como String con JSON crudo
 * (la serialización de los botones queda a cargo de NotificacionSimuladaService).
 */
@Entity
@Table(name = "notificaciones_simuladas")
@Getter
@Setter
@NoArgsConstructor
public class NotificacionSimulada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "turno_id")
    private Turno turno;

    @Column(name = "destinatario_email", nullable = false, length = 255)
    private String destinatarioEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_evento", nullable = false, length = 40)
    private TipoNotificacion tipoEvento;

    @Column(name = "asunto", nullable = false, length = 255)
    private String asunto;

    @Column(name = "cuerpo_html", nullable = false)
    private String cuerpoHtml;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "acciones_json")
    private String accionesJson;

    @CreationTimestamp
    @Column(name = "enviado_at", nullable = false, updatable = false)
    private OffsetDateTime enviadoAt;
}
