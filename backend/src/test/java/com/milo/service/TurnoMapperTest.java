package com.milo.service;

import static com.milo.service.TurnoMapper.Vista.NEGOCIO;
import static com.milo.service.TurnoMapper.Vista.TITULAR;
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
        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, TITULAR);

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
        assertThat(TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, TITULAR).reprogramable()).isTrue();
    }

    @Test
    void noReprogramableConMenosDe48Hs() {
        TurnoResponse r = TurnoMapper.aResponse(turno, MENOS_DE_48H, H48, TITULAR);
        assertThat(r.reprogramable()).isFalse();
        assertThat(r.cancelable()).isTrue();
    }

    @Test
    void enEsperaDeDecisionEsReprogramableSinImportarLas48Hs() {
        turno.setCanceladoPor(CanceladoPor.EMPLEADO);
        TurnoResponse r = TurnoMapper.aResponse(turno, MENOS_DE_48H, H48, TITULAR);
        assertThat(r.esperandoDecisionCliente()).isTrue();
        assertThat(r.reprogramable()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = EstadoTurno.class, names = {"EN_CURSO", "FINALIZADO", "REPROGRAMADO", "CANCELADO"})
    void estadosSinAccionesDelCliente(EstadoTurno estado) {
        turno.setEstado(estado);
        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, TITULAR);
        assertThat(r.reprogramable()).isFalse();
        assertThat(r.cancelable()).isFalse();
    }

    @Test
    void pendientePagoEsCancelablePeroNoReprogramable() {
        turno.setEstado(EstadoTurno.PENDIENTE_PAGO);
        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, TITULAR);
        assertThat(r.cancelable()).isTrue();
        assertThat(r.reprogramable()).isFalse();
    }

    @Test
    void clienteAnonimizadoSeMuestraComoUsuarioAnonimizado() {
        turno.setCliente(Fixtures.cliente("Nombre Real", true));
        assertThat(TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, TITULAR).clienteNombre()).isEqualTo("Usuario Anonimizado");
    }

    // ------------------------------------------------------------------
    // Enmascarado del cliente en checkouts no pagados (vista del negocio)
    // ------------------------------------------------------------------

    @Test
    void pendientePagoEnVistaNegocioEnmascaraNombreYOcultaClienteId() {
        turno.setEstado(EstadoTurno.PENDIENTE_PAGO);
        turno.setMetodoPago(null);

        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, NEGOCIO);

        assertThat(r.clienteNombre()).isEqualTo("J***");
        assertThat(r.clienteId()).isNull();
        assertThat(r.toString()).doesNotContain("Juan").doesNotContain("Perez")
                .doesNotContain(turno.getCliente().getId().toString())
                .doesNotContain(turno.getCliente().getEmail()).doesNotContain(turno.getCliente().getTelefono());
        // El resto del turno se conserva: el negocio sabe que el horario está retenido.
        assertThat(r.id()).isEqualTo(turno.getId());
        assertThat(r.estado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
        assertThat(r.horaInicio()).isEqualTo(turno.getHoraInicio());
        assertThat(r.empleadoNombre()).isEqualTo("Sofia Mendez");
    }

    @Test
    void pendientePagoEnVistaTitularMuestraLosDatosCompletos() {
        turno.setEstado(EstadoTurno.PENDIENTE_PAGO);

        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, TITULAR);

        assertThat(r.clienteNombre()).isEqualTo("Juan Perez");
        assertThat(r.clienteId()).isEqualTo(turno.getCliente().getId());
    }

    @ParameterizedTest
    @EnumSource(value = EstadoTurno.class, names = "PENDIENTE_PAGO", mode = EnumSource.Mode.EXCLUDE)
    void enEstadosConPagoLaVistaNegocioVeAlCliente(EstadoTurno estado) {
        turno.setEstado(estado);

        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, NEGOCIO);

        assertThat(r.clienteNombre()).isEqualTo("Juan Perez");
        assertThat(r.clienteId()).isEqualTo(turno.getCliente().getId());
    }

    @Test
    void pendientePagoDeClienteAnonimizadoSigueSiendoUsuarioAnonimizadoYSinId() {
        turno.setEstado(EstadoTurno.PENDIENTE_PAGO);
        turno.setCliente(Fixtures.cliente("Nombre Real", true));

        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, NEGOCIO);

        assertThat(r.clienteNombre()).isEqualTo("Usuario Anonimizado");
        assertThat(r.clienteId()).isNull();
    }

    @Test
    void elEnmascaradoUsaLaInicialEnMayusculaRespetandoTildesYEspacios() {
        assertThat(TurnoMapper.enmascararNombre("  álvaro Gómez ")).isEqualTo("Á***");
        assertThat(TurnoMapper.enmascararNombre("María Florencia Díaz")).isEqualTo("M***");
        assertThat(TurnoMapper.enmascararNombre("\uD835\uDC00ndrés")).isEqualTo("\uD835\uDC00***");
    }

    @Test
    void sinNombreUtilizableSoloQuedaElSufijo() {
        assertThat(TurnoMapper.enmascararNombre(null)).isEqualTo("***");
        assertThat(TurnoMapper.enmascararNombre("   ")).isEqualTo("***");
    }

    @Test
    void soloSeEnmascaraEnVistaNegocioYCheckoutSinPago() {
        turno.setEstado(EstadoTurno.PENDIENTE_PAGO);
        assertThat(TurnoMapper.debeEnmascararCliente(turno, NEGOCIO)).isTrue();
        assertThat(TurnoMapper.debeEnmascararCliente(turno, TITULAR)).isFalse();
        turno.setEstado(EstadoTurno.CONFIRMADO);
        assertThat(TurnoMapper.debeEnmascararCliente(turno, NEGOCIO)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = CanceladoPor.class, names = {"SISTEMA_EXPIRACION", "CLIENTE", "ADMIN"})
    void checkoutCanceladoSinPagoSigueEnmascaradoParaElNegocio(CanceladoPor por) {
        turno.setEstado(EstadoTurno.CANCELADO);
        turno.setMetodoPago(null);
        turno.setCanceladoPor(por);

        TurnoResponse negocioVe = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, NEGOCIO);
        TurnoResponse titularVe = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, TITULAR);

        assertThat(negocioVe.clienteNombre()).isEqualTo("J***");
        assertThat(negocioVe.clienteId()).isNull();
        assertThat(titularVe.clienteNombre()).isEqualTo("Juan Perez");
    }

    @Test
    void canceladoDespuesDePagarMuestraAlClienteAlNegocio() {
        turno.setEstado(EstadoTurno.CANCELADO);
        turno.setCanceladoPor(CanceladoPor.CLIENTE);

        TurnoResponse r = TurnoMapper.aResponse(turno, JUSTO_48H_ANTES, H48, NEGOCIO);

        assertThat(r.clienteNombre()).isEqualTo("Juan Perez");
        assertThat(r.clienteId()).isEqualTo(turno.getCliente().getId());
    }
}
