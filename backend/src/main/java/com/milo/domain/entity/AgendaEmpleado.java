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
import java.time.LocalTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Franja laboral de un empleado para un día de la semana. Tabla {@code agendas_empleado}.
 * <ul>
 *   <li>{@code diaSemana}: ISO-8601, 1 = lunes ... 7 = domingo ({@link java.time.DayOfWeek#getValue()}).</li>
 *   <li>{@code servicio} nulo: la franja aplica a todos los servicios del empleado.</li>
 *   <li>La BD exige (FK compuesta) que el negocio coincida con el del empleado y el del servicio.</li>
 * </ul>
 */
@Entity
@Table(name = "agendas_empleado")
@Getter
@Setter
@NoArgsConstructor
public class AgendaEmpleado {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id", nullable = false)
    private Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empleado_id", nullable = false)
    private UsuarioNegocio empleado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "servicio_id")
    private Servicio servicio;

    @Column(name = "dia_semana", nullable = false)
    private Integer diaSemana;

    @Column(name = "hora_inicio", nullable = false)
    private LocalTime horaInicio;

    @Column(name = "hora_fin", nullable = false)
    private LocalTime horaFin;

    @Column(name = "intervalo_minutos", nullable = false)
    private Integer intervaloMinutos = 0;

    @Column(name = "duracion_personalizada_minutos")
    private Integer duracionPersonalizadaMinutos;
}
