package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Turno;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.turno.TurnoResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class TurnoMapperTest {

    private static final Duration H48 = Duration.ofHours(48);
    /** Turno el 12/12/2026 10:00 AR = 13:00Z. */
    private static final Instant JUSTO_48H_ANTES = Instant.parse("2026-12-10T13:00:00Z");
    private static final Instant MENOS_DE_48H = Instant.parse("2026-12-10T13:00:01Z");

    private Turno turno;

    @BeforeEach
    void setUp() {
        Negocio negocio = Fixtures.negocio(true);
        var servicio = Fixtures.servicio(negocio, "Limpieza Facial Profunda", 60);
        var empleado = Fixtures.usuario(negocio, "Sofia Mendez", RolSistema.EMPLEADO);
        turno = Fixtures.turno(negocio, empleado, servicio, LocalDate.of(2026, 12, 12), "10:00", "11:00",
                EstadoTurno.CONFIRMADO);
        turno.setCliente(Fixtures.cliente("Juan Perez", false));
        turno.setMetodoPago(MetodoPago.MERCADO_PAGO);
    }

    @Test
    void copiaLosDatosDelTurno() {
        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48);

        assertThat(r.id()).isEqualTo(turno.getId());
        assertThat(r.negocioId()).isEqualTo(turno.getNegocio().getId());
        assertThat(r.negocioNombre()).isEqualTo(turno.getNegocio().getNombre());
        assertThat(r.servicioNombre()).isEqualTo("Limpieza Facial Profunda");
        assertThat(r.empleadoNombre()).isEqualTo("Sofia Mendez");
        assertThat(r.clienteNombre()).isEqualTo("Juan Perez");
        assertThat(r.lugar()).isEqualTo(turno.getLugar());
        assertThat(r.metodoPago()).isEqualTo(MetodoPago.MERCADO_PAGO);
    }

    @Test
    void reprogramableConExactamente48Hs() {
        assertThat(TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48).reprogramable()).isTrue();
    }

    @Test
    void noReprogramableConMenosDe48Hs() {
        TurnoResponse r = TurnoMapper.aResponse(turno, MENOS_DE_48H, H48);
        assertThat(r.reprogramable()).isFalse();
        assertThat(r.cancelable()).isTrue();
    }

    @Test
    void enEsperaDeDecisionEsReprogramableSinImportarLas48Hs() {
        turno.setCanceladoPor(CanceladoPor.EMPLEADO);
        TurnoResponse r = TurnoMapper.aResponse(turno, MENOS_DE_48H, H48);
        assertThat(r.esperandoDecisionCliente()).isTrue();
        assertThat(r.reprogramable()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = EstadoTurno.class, names = {"EN_CURSO", "FINALIZADO", "REPROGRAMADO", "CANCELADO"})
    void estadosSinAccionesDelCliente(EstadoTurno estado) {
        turno.setEstado(estado);
        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48);
        assertThat(r.reprogramable()).isFalse();
        assertThat(r.cancelable()).isFalse();
    }

    @Test
    void pendientePagoEsCancelablePeroNoReprogramable() {
        turno.setEstado(EstadoTurno.PENDIENTE_PAGO);
        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48);
        assertThat(r.cancelable()).isTrue();
        assertThat(r.reprogramable()).isFalse();
    }

    @Test
    void clienteAnonimizadoSeMuestraComoUsuarioAnonimizado() {
        turno.setCliente(Fixtures.cliente("Nombre Real", true));
        assertThat(TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48).clienteNombre()).isEqualTo("Usuario Anonimizado");
    }
}
