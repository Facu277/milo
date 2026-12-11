package com.milo.repository;

import static com.milo.support.SeedIds.*;
import static com.milo.support.TurnoSql.turno;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import com.milo.service.ReglasTurno;
import com.milo.support.IntegracionTestBase;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Restricciones de V1-V4 verificadas en el motor real. Cada test ejecuta a lo sumo UNA sentencia
 * que falla (PostgreSQL aborta la transacción tras el error) y hace rollback al terminar.
 */
@Transactional
@DisplayName("Restricciones de base de datos (PostgreSQL 19 real)")
class RestriccionesBdIT extends IntegracionTestBase {

    static final String UNIQUE = "23505";
    static final String EXCLUSION = "23P01";
    static final String CHECK = "23514";
    static final String FK = "23503";
    static final String NOT_NULL = "23502";

    @Autowired
    TurnoRepository turnoRepository;

    @Autowired
    EntityManager entityManager;

    LocalDate dia;

    @BeforeEach
    void preparar() {
        dia = hoy().plusDays(30).with(TemporalAdjusters.next(DayOfWeek.THURSDAY));
    }

    @Nested
    @DisplayName("Anti-solapamiento de turnos")
    class Solapamiento {

        @Test
        void solapeParcialDelMismoEmpleadoViolaLaExclusionConstraint() {
            turno(jdbc).fecha(dia).horario(LocalTime.of(10, 0), LocalTime.of(11, 0)).insertar();

            assertViola(() -> turno(jdbc).fecha(dia).horario(LocalTime.of(10, 30), LocalTime.of(11, 30)).insertar(),
                    EXCLUSION, "ex_turnos_sin_solapamiento");
        }

        @Test
        void solapeParcialViaJpaSeReconoceComoViolacionDeSlot() {
            turno(jdbc).fecha(dia).horario(LocalTime.of(10, 0), LocalTime.of(11, 0)).insertar();
            Turno solapado = turnoJpa(LocalTime.of(10, 59), LocalTime.of(11, 30));

            Throwable ex = catchThrowable(() -> turnoRepository.saveAndFlush(solapado));

            // La traducción de TurnoService.guardar depende de que el mensaje real del driver
            // permita identificar la restricción: se valida contra PostgreSQL de verdad.
            assertThat(ex).isInstanceOf(DataIntegrityViolationException.class);
            assertThat(ReglasTurno.esViolacionDeSlot((DataIntegrityViolationException) ex)).isTrue();
        }

        @Test
        void turnosContiguosSonValidosPorElRangoSemiabierto() {
            turno(jdbc).fecha(dia).horario(LocalTime.of(10, 0), LocalTime.of(11, 0)).insertar();

            assertThatCode(() -> turno(jdbc).fecha(dia).horario(LocalTime.of(11, 0), LocalTime.of(12, 0)).insertar())
                    .doesNotThrowAnyException();
        }

        @Test
        void elMismoHorarioConOtroEmpleadoEsValido() {
            turno(jdbc).fecha(dia).insertar();

            assertThatCode(() -> turno(jdbc).fecha(dia).empleado(CAMILA_EMPLEADO).servicio(SRV_MANICURIA).insertar())
                    .doesNotThrowAnyException();
        }

        @Test
        void unTurnoCanceladoOReprogramadoLiberaElHorario() {
            turno(jdbc).fecha(dia).estado("CANCELADO").cancelado("SISTEMA_EXPIRACION", "Vencido").insertar();
            turno(jdbc).fecha(dia).estado("REPROGRAMADO").insertar();

            assertThatCode(() -> turno(jdbc).fecha(dia).insertar()).doesNotThrowAnyException();
        }

        @Test
        void indiceUnicoDelSlotActivoRespaldaLaExclusionConstraint() {
            // Con ambas restricciones, el mismo inicio choca primero con la exclusion constraint.
            // Se la quita DENTRO de la transacción del test (el DDL es transaccional en PostgreSQL
            // y vuelve con el rollback) para comprobar que uk_turnos_slot_activo existe y actúa.
            jdbc.execute("alter table turnos drop constraint ex_turnos_sin_solapamiento");
            turno(jdbc).fecha(dia).horario(LocalTime.of(10, 0), LocalTime.of(11, 0)).insertar();

            Throwable ex = catchThrowable(
                    () -> turno(jdbc).fecha(dia).horario(LocalTime.of(10, 0), LocalTime.of(10, 45)).insertar());

            assertViolacion(ex, UNIQUE, "uk_turnos_slot_activo");
            assertThat(ReglasTurno.esViolacionDeSlot((DataIntegrityViolationException) ex)).isTrue();
        }

        @Test
        void indiceUnicoDelSlotIgnoraCanceladosYReprogramados() {
            jdbc.execute("alter table turnos drop constraint ex_turnos_sin_solapamiento");
            turno(jdbc).fecha(dia).estado("CANCELADO").cancelado("CLIENTE", "x").insertar();
            turno(jdbc).fecha(dia).estado("REPROGRAMADO").insertar();

            assertThatCode(() -> turno(jdbc).fecha(dia).insertar()).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("Email único sin distinguir mayúsculas (V4)")
    class EmailUnico {

        @Test
        void clientes() {
            assertViola(() -> jdbc.update("""
                    insert into clientes (nombre_completo, telefono, email, password_hash, acepto_ley_25326,
                                          fecha_consentimiento)
                    values ('Otro Juan', '1155555555', 'JUAN.Perez@Gmail.com', 'x', true, now())
                    """), UNIQUE, "uk_clientes_email_lower");
        }

        @Test
        void usuariosDeNegocio() {
            assertViola(() -> jdbc.update("""
                    insert into usuarios_negocio (negocio_id, nombre_completo, email, password_hash, rol)
                    values (?, 'Otra Lucía', 'Lucia@EsteticaBelgrano.com.ar', 'x', 'EMPLEADO')
                    """, NEGOCIO_BARBERIA), UNIQUE, "uk_usuarios_negocio_email_lower");
        }

        @Test
        void owners() {
            assertViola(() -> jdbc.update(
                    "insert into owners (nombre, email, password_hash) values ('Otro', 'OWNER@milo.app', 'x')"),
                    UNIQUE, "uk_owners_email_lower");
        }
    }

    @Nested
    @DisplayName("Recordatorio de 48 hs único por turno (V3)")
    class RecordatorioUnico {

        @Test
        void segundoRecordatorioDelMismoTurnoSeRechaza() {
            insertarNotificacion(TRN_104, NEGOCIO_BARBERIA, "RECORDATORIO_48HS");

            Throwable ex = catchThrowable(() -> insertarNotificacion(TRN_104, NEGOCIO_BARBERIA, "RECORDATORIO_48HS"));

            assertViolacion(ex, UNIQUE, "uk_notificaciones_recordatorio_48hs");
            assertThat(ReglasTurno.esRecordatorioDuplicado((DataIntegrityViolationException) ex)).isTrue();
        }

        @Test
        void otrosTiposDeEmailPuedenRepetirse() {
            insertarNotificacion(TRN_104, NEGOCIO_BARBERIA, "CONFIRMACION_TURNO");

            assertThatCode(() -> insertarNotificacion(TRN_104, NEGOCIO_BARBERIA, "CONFIRMACION_TURNO"))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("CHECKs de consentimiento (Ley 25.326) y CBU")
    class Checks {

        @Test
        void clienteSinConsentimientoSeRechaza() {
            assertViola(() -> jdbc.update("""
                    insert into clientes (nombre_completo, telefono, email, password_hash, acepto_ley_25326,
                                          fecha_consentimiento)
                    values ('Sin Consentimiento', '1155555555', 'sin.consentimiento@test.com', 'x', false, now())
                    """), CHECK, "ck_clientes_consentimiento");
        }

        @Test
        void clienteSinFechaDeConsentimientoSeRechaza() {
            Throwable ex = catchThrowable(() -> jdbc.update("""
                    insert into clientes (nombre_completo, telefono, email, password_hash, acepto_ley_25326)
                    values ('Sin Fecha', '1155555555', 'sin.fecha@test.com', 'x', true)
                    """));

            assertThat(sqlException(ex).getSQLState()).isEqualTo(NOT_NULL);
        }

        @Test
        void negocioSinConsentimientoSeRechaza() {
            assertViola(() -> jdbc.update("update negocios set acepto_ley_25326 = false where id = ?",
                    NEGOCIO_BELGRANO), CHECK, "ck_negocios_consentimiento");
        }

        @Test
        void cbuConMenosDe22DigitosSeRechaza() {
            assertViola(() -> jdbc.update("update negocios set cbu = '000000310004589210441' where id = ?",
                    NEGOCIO_BELGRANO), CHECK, "ck_negocios_cbu");
        }

        @Test
        void cbuNoNumericoSeRechaza() {
            assertViola(() -> jdbc.update("update negocios set cbu = '00000031000458921044AB' where id = ?",
                    NEGOCIO_BELGRANO), CHECK, "ck_negocios_cbu");
        }

        @Test
        void cbuDe22DigitosONuloEsValido() {
            assertThatCode(() -> {
                jdbc.update("update negocios set cbu = '1234567890123456789012' where id = ?", NEGOCIO_BELGRANO);
                jdbc.update("update negocios set cbu = null where id = ?", NEGOCIO_BARBERIA);
            }).doesNotThrowAnyException();
        }

        @Test
        void negocioDeshabilitadoSinMotivoSeRechaza() {
            assertViola(() -> jdbc.update(
                    "update negocios set estado = 'DESHABILITADO', motivo_suspension = '  ' where id = ?",
                    NEGOCIO_BELGRANO), CHECK, "ck_negocios_motivo_suspension");
        }

        @Test
        void cancelacionDelEmpleadoSinMotivoSeRechaza() {
            assertViola(() -> turno(jdbc).fecha(dia).cancelado("EMPLEADO", " ").insertar(),
                    CHECK, "ck_turnos_motivo_empleado");
        }

        @Test
        void turnoCanceladoSinAutorSeRechaza() {
            assertViola(() -> turno(jdbc).fecha(dia).estado("CANCELADO").insertar(),
                    CHECK, "ck_turnos_cancelado_requiere_autor");
        }

        @Test
        void pendienteDePagoSinBloqueoSeRechaza() {
            assertViola(() -> turno(jdbc).fecha(dia).estado("PENDIENTE_PAGO").metodoPago(null).insertar(),
                    CHECK, "ck_turnos_bloqueo_pendiente");
        }
    }

    @Nested
    @DisplayName("FKs compuestas: aislamiento multi-tenant a nivel motor")
    class FksCompuestas {

        @Test
        void turnoConEmpleadoDeOtroNegocio() {
            assertViola(() -> turno(jdbc).fecha(dia).negocio(NEGOCIO_BELGRANO).empleado(LUCAS_EMPLEADO)
                    .servicio(SRV_LIMPIEZA_FACIAL).insertar(), FK, "fk_turnos_empleado");
        }

        @Test
        void turnoConServicioDeOtroNegocio() {
            assertViola(() -> turno(jdbc).fecha(dia).negocio(NEGOCIO_BELGRANO).empleado(SOFIA_EMPLEADO)
                    .servicio(SRV_CORTE_CLASICO).insertar(), FK, "fk_turnos_servicio");
        }

        @Test
        void habilitacionEmpleadoServicioEntreNegocios() {
            assertViola(() -> jdbc.update(
                    "insert into empleado_servicio (empleado_id, servicio_id, negocio_id) values (?, ?, ?)",
                    SOFIA_EMPLEADO, SRV_FADE, NEGOCIO_BELGRANO), FK, "fk_empleado_servicio_servicio");
        }

        @Test
        void agendaConEmpleadoDeOtroNegocio() {
            assertViola(() -> jdbc.update("""
                    insert into agendas_empleado (negocio_id, empleado_id, dia_semana, hora_inicio, hora_fin)
                    values (?, ?, 1, '09:00', '12:00')
                    """, NEGOCIO_BARBERIA, SOFIA_EMPLEADO), FK, "fk_agendas_empleado_empleado");
        }

        @Test
        void notificacionDeUnTurnoDeOtroNegocio() {
            assertViola(() -> insertarNotificacion(TRN_101, NEGOCIO_BARBERIA, "CONFIRMACION_TURNO"),
                    FK, "fk_notificaciones_turno");
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private void insertarNotificacion(UUID turnoId, UUID negocioId, String tipo) {
        jdbc.update("""
                insert into notificaciones_simuladas (negocio_id, turno_id, destinatario_email, tipo_evento, asunto,
                                                      cuerpo_html)
                values (?, ?, 'destino@test.com', ?, 'Asunto', '<p>Cuerpo</p>')
                """, negocioId, turnoId, tipo);
    }

    private Turno turnoJpa(LocalTime inicio, LocalTime fin) {
        Turno turno = new Turno();
        turno.setCodigoReserva("IT-JPA-" + UUID.randomUUID().toString().substring(0, 8));
        turno.setNegocio(entityManager.getReference(Negocio.class, NEGOCIO_BELGRANO));
        turno.setCliente(entityManager.getReference(Cliente.class, JUAN_CLIENTE));
        turno.setEmpleado(entityManager.getReference(UsuarioNegocio.class, SOFIA_EMPLEADO));
        turno.setServicio(entityManager.getReference(Servicio.class, SRV_LIMPIEZA_FACIAL));
        turno.setFecha(dia);
        turno.setHoraInicio(inicio);
        turno.setHoraFin(fin);
        turno.setLugar("Local de prueba");
        turno.setEstado(EstadoTurno.PENDIENTE_PAGO);
        turno.setMontoArs(new BigDecimal("28500.00"));
        turno.setMetodoPago(MetodoPago.MERCADO_PAGO);
        turno.setBloqueoExpiraEn(OffsetDateTime.now().plusMinutes(15));
        return turno;
    }

    private static void assertViola(ThrowingCallable accion, String sqlState, String restriccion) {
        assertViolacion(catchThrowable(accion), sqlState, restriccion);
    }

    private static void assertViolacion(Throwable ex, String sqlState, String restriccion) {
        assertThat(ex).as("se esperaba la violación de %s", restriccion)
                .isInstanceOf(DataIntegrityViolationException.class);
        SQLException sql = sqlException(ex);
        assertThat(sql.getSQLState()).isEqualTo(sqlState);
        assertThat((Object) sql).isInstanceOf(PSQLException.class);
        assertThat(((PSQLException) sql).getServerErrorMessage().getConstraint()).isEqualTo(restriccion);
    }

    private static SQLException sqlException(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql) {
                return sql;
            }
        }
        throw new AssertionError("Sin SQLException en la cadena de causas", ex);
    }
}
