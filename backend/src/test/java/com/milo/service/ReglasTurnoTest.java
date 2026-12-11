package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.RolSistema;
import com.milo.exception.TransicionEstadoInvalidaException;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;

class ReglasTurnoTest {

    private static final LocalDate FECHA = LocalDate.of(2026, 12, 12);
    private Turno turno;

    @BeforeEach
    void setUp() {
        Negocio negocio = Fixtures.negocio(true);
        Servicio servicio = Fixtures.servicio(negocio, "Limpieza Facial Profunda", 60);
        UsuarioNegocio empleado = Fixtures.usuario(negocio, "Sofia Mendez", RolSistema.EMPLEADO);
        turno = Fixtures.turno(negocio, empleado, servicio, FECHA, "10:00", "11:00", EstadoTurno.CONFIRMADO);
    }

    @Nested
    class Transicionar {

        @Test
        void aplicaTransicionValida() {
            ReglasTurno.transicionar(turno, EstadoTurno.EN_CURSO);
            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.EN_CURSO);
        }

        @Test
        void rechazaTransicionInvalidaSinModificarEstado() {
            assertThatThrownBy(() -> ReglasTurno.transicionar(turno, EstadoTurno.FINALIZADO))
                    .isInstanceOf(TransicionEstadoInvalidaException.class)
                    .satisfies(e -> {
                        TransicionEstadoInvalidaException ex = (TransicionEstadoInvalidaException) e;
                        assertThat(ex.getOrigen()).isEqualTo(EstadoTurno.CONFIRMADO);
                        assertThat(ex.getDestino()).isEqualTo(EstadoTurno.FINALIZADO);
                        assertThat(ex.getCodigo()).isEqualTo(TransicionEstadoInvalidaException.CODIGO);
                    });
            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
        }

        @Test
        void rechazaTurnoSinEstado() {
            turno.setEstado(null);
            assertThatThrownBy(() -> ReglasTurno.transicionar(turno, EstadoTurno.CONFIRMADO))
                    .isInstanceOf(TransicionEstadoInvalidaException.class);
        }
    }

    @Nested
    class EsperandoDecisionCliente {

        @Test
        void confirmadoConCanceladoPorEsEspera() {
            turno.setCanceladoPor(CanceladoPor.EMPLEADO);
            assertThat(ReglasTurno.esperandoDecisionCliente(turno)).isTrue();
        }

        @Test
        void confirmadoSinCanceladoPorNoEsEspera() {
            assertThat(ReglasTurno.esperandoDecisionCliente(turno)).isFalse();
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = "CONFIRMADO", mode = EnumSource.Mode.EXCLUDE)
        void otrosEstadosNuncaSonEspera(EstadoTurno estado) {
            turno.setEstado(estado);
            turno.setCanceladoPor(CanceladoPor.ADMIN);
            assertThat(ReglasTurno.esperandoDecisionCliente(turno)).isFalse();
        }
    }

    @Nested
    class Anticipacion48Hs {

        private final Duration h48 = Duration.ofHours(48);

        @Test
        void inicioSeInterpretaEnHoraDeArgentina() {
            assertThat(ReglasTurno.inicio(turno))
                    .isEqualTo(ZonedDateTime.of(FECHA.atTime(10, 0), Fixtures.ZONA).toInstant());
            assertThat(ReglasTurno.inicio(turno)).isEqualTo(Instant.parse("2026-12-12T13:00:00Z"));
        }

        @Test
        void exactamente48HsCumple() {
            Instant ahora = Instant.parse("2026-12-10T13:00:00Z");
            assertThat(ReglasTurno.cumpleAnticipacion(turno, ahora, h48)).isTrue();
        }

        @Test
        void unSegundoMenosNoCumple() {
            Instant ahora = Instant.parse("2026-12-10T13:00:01Z");
            assertThat(ReglasTurno.cumpleAnticipacion(turno, ahora, h48)).isFalse();
        }

        @Test
        void tiempoHastaInicioNegativoSiYaEmpezo() {
            Instant ahora = Instant.parse("2026-12-12T13:30:00Z");
            assertThat(ReglasTurno.tiempoHastaInicio(turno, ahora)).isEqualTo(Duration.ofMinutes(-30));
        }
    }

    @Nested
    class Bloqueo15Min {

        private final OffsetDateTime ahora = OffsetDateTime.parse("2026-12-10T10:00:00-03:00");

        @Test
        void venceEnElMismoInstanteSigueVigente() {
            turno.setBloqueoExpiraEn(ahora);
            assertThat(ReglasTurno.bloqueoVigente(turno, ahora)).isTrue();
        }

        @Test
        void vencidoPorUnNanosegundoNoEsVigente() {
            turno.setBloqueoExpiraEn(ahora.minusNanos(1));
            assertThat(ReglasTurno.bloqueoVigente(turno, ahora)).isFalse();
        }

        @Test
        void futuroEsVigente() {
            turno.setBloqueoExpiraEn(ahora.plusMinutes(15));
            assertThat(ReglasTurno.bloqueoVigente(turno, ahora)).isTrue();
        }

        @Test
        void sinBloqueoNoEsVigente() {
            turno.setBloqueoExpiraEn(null);
            assertThat(ReglasTurno.bloqueoVigente(turno, ahora)).isFalse();
        }

        @Test
        void mismoInstanteEnOtraZonaHorariaSigueVigente() {
            turno.setBloqueoExpiraEn(OffsetDateTime.parse("2026-12-10T13:00:00Z"));
            assertThat(ReglasTurno.bloqueoVigente(turno, ahora)).isTrue();
        }
    }

    @Nested
    class TraduccionDeViolaciones {

        @Test
        void unicoDelSlotActivoEsViolacionDeSlot() {
            assertThat(ReglasTurno.esViolacionDeSlot(violacion("23505",
                    "ERROR: duplicate key value violates unique constraint \"uk_turnos_slot_activo\""))).isTrue();
        }

        @Test
        void exclusionConstraintEsViolacionDeSlotAunqueElMensajeNoNombreLaRestriccion() {
            assertThat(ReglasTurno.esViolacionDeSlot(violacion("23P01", "conflicting key value"))).isTrue();
        }

        @Test
        void otroUnicoNoEsViolacionDeSlot() {
            assertThat(ReglasTurno.esViolacionDeSlot(violacion("23505",
                    "duplicate key value violates unique constraint \"uk_turnos_codigo_reserva\""))).isFalse();
        }

        @Test
        void checkConstraintNoEsViolacionDeSlot() {
            assertThat(ReglasTurno.esViolacionDeSlot(violacion("23514", "ck_turnos_motivo_empleado"))).isFalse();
        }

        @Test
        void nombreDeLaRestriccionEnElMensajeExternoTambienSeDetecta() {
            DataIntegrityViolationException ex = new DataIntegrityViolationException(
                    "could not execute statement [uk_turnos_slot_activo]");
            assertThat(ReglasTurno.esViolacionDeSlot(ex)).isTrue();
        }

        @Test
        void deadlockSeDetectaEnLaCadenaDeCausas() {
            PessimisticLockingFailureException ex = new PessimisticLockingFailureException("deadlock",
                    new RuntimeException("wrap", new SQLException("deadlock detected", "40P01")));
            assertThat(ReglasTurno.esDeadlock(ex)).isTrue();
        }

        @Test
        void lockTimeoutNoEsDeadlock() {
            PessimisticLockingFailureException ex = new PessimisticLockingFailureException("timeout",
                    new SQLException("lock not available", "55P03"));
            assertThat(ReglasTurno.esDeadlock(ex)).isFalse();
            assertThat(ReglasTurno.esDeadlock(null)).isFalse();
        }

        @Test
        void deadlockEnGetNextExceptionEncadenadoSeDetecta() {
            SQLException primera = new SQLException("batch aborted", "25P02");
            SQLException segunda = new SQLException("current transaction is aborted", "25P02");
            primera.setNextException(segunda);
            segunda.setNextException(new SQLException("deadlock detected", "40P01"));
            assertThat(ReglasTurno.esDeadlock(new DataIntegrityViolationException("batch", primera))).isTrue();
        }

        @Test
        void deadlockEnExcepcionSuprimidaSeDetecta() {
            RuntimeException ex = new RuntimeException("rollback falló");
            ex.addSuppressed(new SQLException("deadlock detected", "40P01"));
            assertThat(ReglasTurno.esDeadlock(ex)).isTrue();
        }

        @Test
        void deadlockEnJdbcExceptionDeHibernateSeDetecta() {
            assertThat(ReglasTurno.esDeadlock(new org.hibernate.exception.LockAcquisitionException("x",
                    new SQLException("deadlock detected", "40P01")))).isTrue();
        }

        @Test
        void cadenaConCicloNoProvocaBucleInfinito() {
            RuntimeException a = new RuntimeException("a");
            RuntimeException b = new RuntimeException("b", a);
            a.addSuppressed(b);
            assertThat(ReglasTurno.esDeadlock(b)).isFalse();
        }

        @Test
        void recordatorioDuplicadoSeDetecta() {
            assertThat(ReglasTurno.esRecordatorioDuplicado(violacion("23505",
                    "duplicate key value violates unique constraint \"uk_notificaciones_recordatorio_48hs\""))).isTrue();
            assertThat(ReglasTurno.esRecordatorioDuplicado(violacion("23505", "otra_restriccion"))).isFalse();
        }
    }

    static DataIntegrityViolationException violacion(String sqlState, String mensaje) {
        return new DataIntegrityViolationException("could not execute statement",
                new SQLException(mensaje, sqlState));
    }
}
