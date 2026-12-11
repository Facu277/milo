package com.milo.support;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Builder de filas de {@code turnos} insertadas con SQL plano: permite armar estados que el
 * servicio no generaría directamente (o violar restricciones a propósito).
 */
public final class TurnoSql {

    private static final AtomicInteger SECUENCIA = new AtomicInteger();

    private final JdbcTemplate jdbc;
    private UUID id = UUID.randomUUID();
    private String codigo = "IT-" + String.format("%06d", SECUENCIA.incrementAndGet());
    private UUID negocioId = SeedIds.NEGOCIO_BELGRANO;
    private UUID clienteId = SeedIds.JUAN_CLIENTE;
    private UUID empleadoId = SeedIds.SOFIA_EMPLEADO;
    private UUID servicioId = SeedIds.SRV_LIMPIEZA_FACIAL;
    private LocalDate fecha;
    private LocalTime horaInicio = LocalTime.of(10, 0);
    private LocalTime horaFin = LocalTime.of(11, 0);
    private String estado = "CONFIRMADO";
    private BigDecimal monto = new BigDecimal("1000.00");
    private String metodoPago = "MERCADO_PAGO";
    private String comprobanteUrl;
    private OffsetDateTime bloqueoExpiraEn;
    private String motivoCancelacion;
    private String canceladoPor;
    private boolean reembolsado;

    private TurnoSql(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public static TurnoSql turno(JdbcTemplate jdbc) {
        return new TurnoSql(jdbc);
    }

    public TurnoSql codigo(String codigo) {
        this.codigo = codigo;
        return this;
    }

    public TurnoSql negocio(UUID negocioId) {
        this.negocioId = negocioId;
        return this;
    }

    public TurnoSql cliente(UUID clienteId) {
        this.clienteId = clienteId;
        return this;
    }

    public TurnoSql empleado(UUID empleadoId) {
        this.empleadoId = empleadoId;
        return this;
    }

    public TurnoSql servicio(UUID servicioId) {
        this.servicioId = servicioId;
        return this;
    }

    public TurnoSql fecha(LocalDate fecha) {
        this.fecha = fecha;
        return this;
    }

    public TurnoSql horario(LocalTime inicio, LocalTime fin) {
        this.horaInicio = inicio;
        this.horaFin = fin;
        return this;
    }

    public TurnoSql estado(String estado) {
        this.estado = estado;
        return this;
    }

    public TurnoSql monto(String monto) {
        this.monto = new BigDecimal(monto);
        return this;
    }

    public TurnoSql metodoPago(String metodoPago) {
        this.metodoPago = metodoPago;
        return this;
    }

    public TurnoSql comprobante(String comprobanteUrl) {
        this.comprobanteUrl = comprobanteUrl;
        return this;
    }

    public TurnoSql bloqueo(OffsetDateTime bloqueoExpiraEn) {
        this.bloqueoExpiraEn = bloqueoExpiraEn;
        return this;
    }

    public TurnoSql cancelado(String canceladoPor, String motivo) {
        this.canceladoPor = canceladoPor;
        this.motivoCancelacion = motivo;
        return this;
    }

    public TurnoSql reembolsado(boolean reembolsado) {
        this.reembolsado = reembolsado;
        return this;
    }

    /** Inserta la fila y devuelve su id. */
    public UUID insertar() {
        if (fecha == null) {
            throw new IllegalStateException("fecha obligatoria");
        }
        jdbc.update("""
                insert into turnos (id, codigo_reserva, negocio_id, cliente_id, empleado_id, servicio_id, fecha,
                                    hora_inicio, hora_fin, lugar, estado, monto_ars, metodo_pago, comprobante_url,
                                    bloqueo_expira_en, motivo_cancelacion, cancelado_por, reembolsado)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, 'Local de prueba', ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, codigo, negocioId, clienteId, empleadoId, servicioId, Date.valueOf(fecha),
                Time.valueOf(horaInicio), Time.valueOf(horaFin), estado, monto, metodoPago, comprobanteUrl,
                bloqueoExpiraEn, motivoCancelacion, canceladoPor, reembolsado);
        return id;
    }
}
