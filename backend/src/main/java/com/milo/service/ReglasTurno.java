package com.milo.service;

import com.milo.config.ClockConfig;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.EstadoTurno;
import com.milo.exception.TransicionEstadoInvalidaException;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import org.hibernate.JDBCException;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Reglas puras del turno compartidas por TurnoService, PagoSimuladoService,
 * CancelacionService y el recordatorio de 48 hs. Sin estado ni dependencias: se testean
 * directamente.
 *
 * <h2>Cancelación por emergencia: "esperando decisión del cliente"</h2>
 * No se inventan estados (docs/02 §3 son fijos). Cuando el EMPLEADO (o el ADMIN) cancela por
 * imprevisto, el turno <b>sigue {@code CONFIRMADO}</b> y queda marcado con
 * {@code canceladoPor} ({@code EMPLEADO}/{@code ADMIN}) + {@code motivoCancelacion}. Esa
 * combinación ({@code CONFIRMADO} con {@code canceladoPor != null}) significa "esperando la
 * decisión del cliente". El cliente luego elige:
 * <ul>
 *   <li>Reprogramar sin cargo: {@code CONFIRMADO → REPROGRAMADO} + turno nuevo
 *       {@code CONFIRMADO} con el mismo pago (sin regla de 48 hs).</li>
 *   <li>Cancelar con reembolso: {@code CONFIRMADO → CANCELADO}, {@code reembolsado = true},
 *       {@code canceladoPor} se conserva (el origen fue el negocio).</li>
 * </ul>
 * Ventajas: ambas salidas son transiciones válidas; mientras espera, el dinero sigue retenido
 * y cuenta como facturado (criterio {@code FACTURABLE} sin cambios); el horario sigue
 * ocupado (el prestador no está disponible); el CHECK {@code ck_turnos_motivo_empleado}
 * garantiza el motivo.
 */
public final class ReglasTurno {

    public static final String SQLSTATE_UNIQUE = "23505";
    public static final String SQLSTATE_EXCLUSION = "23P01";
    public static final String SQLSTATE_DEADLOCK = "40P01";
    public static final String UK_SLOT_ACTIVO = "uk_turnos_slot_activo";
    public static final String EX_SIN_SOLAPAMIENTO = "ex_turnos_sin_solapamiento";
    public static final String UK_RECORDATORIO_48HS = "uk_notificaciones_recordatorio_48hs";

    private ReglasTurno() {
    }

    /**
     * Aplica una transición validada por la máquina de estados de {@link EstadoTurno}.
     *
     * @throws TransicionEstadoInvalidaException (422) si la transición no está permitida
     */
    public static void transicionar(Turno turno, EstadoTurno destino) {
        EstadoTurno origen = turno.getEstado();
        if (origen == null || !origen.puedeTransicionarA(destino)) {
            throw new TransicionEstadoInvalidaException(origen, destino);
        }
        turno.setEstado(destino);
    }

    /** Turno cancelado por imprevisto del prestador, pendiente de la elección del cliente. */
    public static boolean esperandoDecisionCliente(Turno turno) {
        return turno.getEstado() == EstadoTurno.CONFIRMADO && turno.getCanceladoPor() != null;
    }

    /** Instante de inicio del turno (fecha y hora locales del local, en Argentina). */
    public static Instant inicio(Turno turno) {
        return turno.getFecha().atTime(turno.getHoraInicio()).atZone(ClockConfig.ZONA_ARGENTINA).toInstant();
    }

    /** Tiempo que falta para el inicio (negativo si ya empezó). */
    public static Duration tiempoHastaInicio(Turno turno, Instant ahora) {
        return Duration.between(ahora, inicio(turno));
    }

    /** {@code true} si faltan al menos {@code anticipacion} para el inicio (regla de 48 hs). */
    public static boolean cumpleAnticipacion(Turno turno, Instant ahora, Duration anticipacion) {
        return tiempoHastaInicio(turno, ahora).compareTo(anticipacion) >= 0;
    }

    /** Bloqueo de 10 min vigente: vencido = {@code bloqueoExpiraEn < ahora} (docs/02 §2.4). */
    public static boolean bloqueoVigente(Turno turno, OffsetDateTime ahora) {
        return turno.getBloqueoExpiraEn() != null && !turno.getBloqueoExpiraEn().isBefore(ahora);
    }

    /**
     * {@code true} si la violación de integridad corresponde a un choque de horario del mismo
     * empleado: exclusion constraint (SQLSTATE 23P01) o índice único parcial del slot (23505
     * sobre {@code uk_turnos_slot_activo}).
     */
    public static boolean esViolacionDeSlot(DataIntegrityViolationException ex) {
        return violaRestriccion(ex, SQLSTATE_EXCLUSION, EX_SIN_SOLAPAMIENTO)
                || violaRestriccion(ex, SQLSTATE_UNIQUE, UK_SLOT_ACTIVO);
    }

    /**
     * {@code true} si PostgreSQL abortó la transacción por deadlock (SQLSTATE 40P01). Al
     * insertar un turno solo ocurre cuando varias reservas compiten en simultáneo por el mismo
     * rango del mismo empleado (índice único + exclusion constraint): se trata como slot tomado.
     *
     * <p>Spring puede entregar el deadlock con distintos envoltorios según el punto en que se
     * detecte ({@code CannotAcquireLockException}, {@code PessimisticLockingFailureException},
     * {@code DataIntegrityViolationException}, {@code JpaSystemException},
     * {@code TransactionSystemException}, {@code PersistenceException} de Hibernate...). Por
     * eso no se mira el tipo externo sino el SQLSTATE en TODA la cadena: causas,
     * {@link SQLException#getNextException()} (lotes JDBC), excepciones suprimidas y el
     * SQLSTATE que expone {@link org.hibernate.JDBCException}.
     */
    public static boolean esDeadlock(Throwable ex) {
        return tieneSqlState(ex, SQLSTATE_DEADLOCK);
    }

    /** Busca el SQLSTATE indicado en toda la cadena de causas (con protección contra ciclos). */
    static boolean tieneSqlState(Throwable ex, String sqlState) {
        Set<Throwable> visitadas = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Throwable> pendientes = new ArrayDeque<>();
        if (ex != null) {
            pendientes.push(ex);
        }
        while (!pendientes.isEmpty()) {
            Throwable t = pendientes.pop();
            if (!visitadas.add(t)) {
                continue;
            }
            if (t instanceof SQLException sql) {
                if (sqlState.equals(sql.getSQLState())) {
                    return true;
                }
                if (sql.getNextException() != null) {
                    pendientes.push(sql.getNextException());
                }
            }
            if (t instanceof JDBCException jdbc && sqlState.equals(jdbc.getSQLState())) {
                return true;
            }
            if (t.getCause() != null) {
                pendientes.push(t.getCause());
            }
            for (Throwable suprimida : t.getSuppressed()) {
                pendientes.push(suprimida);
            }
        }
        return false;
    }

    /** {@code true} si se violó el índice único del recordatorio de 48 hs. */
    public static boolean esRecordatorioDuplicado(DataIntegrityViolationException ex) {
        return violaRestriccion(ex, SQLSTATE_UNIQUE, UK_RECORDATORIO_48HS);
    }

    /**
     * Busca en la cadena de causas un {@link SQLException} con el SQLSTATE indicado, o un
     * mensaje que mencione la restricción. Con 23P01 alcanza el SQLSTATE (solo hay una
     * exclusion constraint en el esquema).
     */
    static boolean violaRestriccion(Throwable ex, String sqlState, String restriccion) {
        String nombre = restriccion.toLowerCase(Locale.ROOT);
        for (Throwable t = ex; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof SQLException sql && sqlState.equals(sql.getSQLState())) {
                if (SQLSTATE_EXCLUSION.equals(sqlState) || contiene(sql.getMessage(), nombre)) {
                    return true;
                }
            }
            if (contiene(t.getMessage(), nombre)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contiene(String mensaje, String nombre) {
        return mensaje != null && mensaje.toLowerCase(Locale.ROOT).contains(nombre);
    }
}
