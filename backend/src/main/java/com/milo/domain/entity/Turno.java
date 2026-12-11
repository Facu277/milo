package com.milo.domain.entity;

import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

/**
 * Turno reservado. Tabla {@code turnos}.
 * <p>Restricciones relevantes a nivel BD (traducir sus violaciones en la capa service):
 * <ul>
 *   <li>{@code uk_turnos_slot_activo}: mismo empleado/fecha/hora_inicio en turnos activos.</li>
 *   <li>{@code ex_turnos_sin_solapamiento}: solapamiento de rangos para el mismo empleado
 *       (estado distinto de CANCELADO/REPROGRAMADO).</li>
 *   <li>{@code ck_turnos_motivo_empleado}: motivo obligatorio si cancela el EMPLEADO.</li>
 *   <li>{@code ck_turnos_cancelado_requiere_autor}: CANCELADO exige {@code canceladoPor}.</li>
 *   <li>{@code ck_turnos_bloqueo_pendiente}: PENDIENTE_PAGO exige {@code bloqueoExpiraEn}.</li>
 *   <li>FKs compuestas: empleado y servicio deben pertenecer al mismo negocio del turno.</li>
 * </ul>
 */
@Entity
@Table(name = "turnos")
@Getter
@Setter
@NoArgsConstructor
public class Turno {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "codigo_reserva", nullable = false, unique = true, length = 20)
    private String codigoReserva;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empleado_id", nullable = false)
    private UsuarioNegocio empleado;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "servicio_id", nullable = false)
    private Servicio servicio;

    @Column(name = "fecha", nullable = false)
    private LocalDate fecha;

    @Column(name = "hora_inicio", nullable = false)
    private LocalTime horaInicio;

    @Column(name = "hora_fin", nullable = false)
    private LocalTime horaFin;

    /** Copia de {@code negocio.direccionLocal} al momento de reservar. */
    @Column(name = "lugar", nullable = false, length = 255)
    private String lugar;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoTurno estado;

    @Column(name = "monto_ars", nullable = false, precision = 12, scale = 2)
    private BigDecimal montoArs;

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_pago", length = 20)
    private MetodoPago metodoPago;

    @Column(name = "comprobante_url", length = 500)
    private String comprobanteUrl;

    @Column(name = "bloqueo_expira_en")
    private OffsetDateTime bloqueoExpiraEn;

    @Column(name = "motivo_cancelacion")
    private String motivoCancelacion;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancelado_por", length = 20)
    private CanceladoPor canceladoPor;

    @Column(name = "reembolsado", nullable = false)
    private boolean reembolsado = false;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
