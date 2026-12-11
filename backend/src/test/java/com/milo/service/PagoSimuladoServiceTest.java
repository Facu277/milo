package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.milo.config.security.AuthContext;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.ClienteNegocio;
import com.milo.domain.entity.ClienteNegocioId;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.pago.ComprobanteTransferenciaRequest;
import com.milo.dto.pago.DatosTransferenciaResponse;
import com.milo.dto.pago.PagoMercadoPagoRequest;
import com.milo.dto.pago.PagoResponse;
import com.milo.dto.pago.ResultadoPagoSimulado;
import com.milo.exception.BloqueoExpiradoException;
import com.milo.exception.ConflictoException;
import com.milo.exception.MiloException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.TurnoRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class PagoSimuladoServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);
    private static final Clock CLOCK = Fixtures.clockEn(HOY, LocalTime.of(10, 0));
    private static final OffsetDateTime AHORA = OffsetDateTime.now(CLOCK);

    @Mock private TurnoRepository turnoRepository;
    @Mock private ClienteNegocioRepository clienteNegocioRepository;
    @Mock private TurnoService turnoService;
    @Mock private NotificacionSimuladaService notificacionService;
    @Mock private AuthContext authContext;

    private PagoSimuladoService service;
    private Negocio negocio;
    private Cliente cliente;
    private Turno turno;

    @BeforeEach
    void setUp() {
        service = new PagoSimuladoService(turnoRepository, clienteNegocioRepository, turnoService, notificacionService,
                authContext, CLOCK);
        negocio = Fixtures.negocio(true);
        Servicio servicio = Fixtures.servicio(negocio, "Limpieza Facial Profunda", 60);
        UsuarioNegocio sofia = Fixtures.usuario(negocio, "Sofia Mendez", RolSistema.EMPLEADO);
        cliente = Fixtures.cliente("Juan Perez", false);
        turno = Fixtures.turno(negocio, sofia, servicio, HOY.plusDays(3), "10:00", "11:00", EstadoTurno.PENDIENTE_PAGO);
        turno.setCodigoReserva("TRN-ABC234");
        turno.setCliente(cliente);
        turno.setBloqueoExpiraEn(AHORA.plusMinutes(10));
        lenient().when(authContext.usuarioActual())
                .thenReturn(new UsuarioAutenticado(cliente.getId(), cliente.getEmail(), RolSistema.CLIENTE, null));
        lenient().when(turnoRepository.bloquearDeCliente(turno.getId(), cliente.getId())).thenReturn(Optional.of(turno));
        lenient().when(turnoRepository.findConDetalleByIdAndClienteId(turno.getId(), cliente.getId()))
                .thenReturn(Optional.of(turno));
        lenient().when(turnoService.aResponse(any(Turno.class)))
                .thenAnswer(inv -> TurnoMapper.aResponse(inv.getArgument(0), CLOCK.instant(), Duration.ofHours(48),
                        TurnoMapper.Vista.TITULAR));
    }

    private PagoMercadoPagoRequest mp(ResultadoPagoSimulado resultado) {
        return new PagoMercadoPagoRequest(turno.getId(), resultado);
    }

    private ComprobanteTransferenciaRequest comprobante(String nombre, String tipo) {
        return new ComprobanteTransferenciaRequest(turno.getId(), nombre, tipo);
    }

    private void verificarSinEfectos() {
        verify(turnoRepository, never()).save(any());
        verify(clienteNegocioRepository, never()).save(any());
        verifyNoInteractions(notificacionService);
    }

    @Nested
    class MercadoPago {

        @Test
        void aprobadoConfirmaDirectoGuardaMetodoPagoVinculaClienteYEnviaEmail1() {
            when(clienteNegocioRepository.existsById(any())).thenReturn(false);

            PagoResponse r = service.pagarConMercadoPago(mp(ResultadoPagoSimulado.APROBADO));

            ArgumentCaptor<Turno> guardado = ArgumentCaptor.forClass(Turno.class);
            verify(turnoRepository).save(guardado.capture());
            assertThat(guardado.getValue().getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            assertThat(guardado.getValue().getMetodoPago()).isEqualTo(MetodoPago.MERCADO_PAGO);
            assertThat(guardado.getValue().getComprobanteUrl()).isNull();

            ArgumentCaptor<ClienteNegocio> vinculo = ArgumentCaptor.forClass(ClienteNegocio.class);
            verify(clienteNegocioRepository).save(vinculo.capture());
            assertThat(vinculo.getValue().getCliente()).isSameAs(cliente);
            assertThat(vinculo.getValue().getNegocio()).isSameAs(negocio);
            assertThat(vinculo.getValue().getPrimerTurnoAt()).isEqualTo(AHORA);
            assertThat(vinculo.getValue().getId()).isEqualTo(new ClienteNegocioId(cliente.getId(), negocio.getId()));

            verify(notificacionService).enviarConfirmacion(turno);
            assertThat(r.resultado()).isEqualTo(ResultadoPagoSimulado.APROBADO);
            assertThat(r.turno().estado()).isEqualTo(EstadoTurno.CONFIRMADO);
            assertThat(r.turno().metodoPago()).isEqualTo(MetodoPago.MERCADO_PAGO);
        }

        @Test
        void elEmailSeEnviaDespuesDeGuardarElTurnoConfirmado() {
            when(clienteNegocioRepository.existsById(any())).thenReturn(false);

            service.pagarConMercadoPago(mp(ResultadoPagoSimulado.APROBADO));

            InOrder orden = inOrder(turnoRepository, notificacionService);
            orden.verify(turnoRepository).save(turno);
            orden.verify(notificacionService).enviarConfirmacion(turno);
        }

        @Test
        void aprobadoNoDuplicaElVinculoSiElClienteYaEstaEnLaCartera() {
            when(clienteNegocioRepository.existsById(new ClienteNegocioId(cliente.getId(), negocio.getId())))
                    .thenReturn(true);

            service.pagarConMercadoPago(mp(ResultadoPagoSimulado.APROBADO));

            verify(clienteNegocioRepository, never()).save(any());
            verify(notificacionService).enviarConfirmacion(turno);
            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
        }

        @Test
        void rechazadoNoConfirmaNiNotificaYPermiteReintentar() {
            PagoResponse r = service.pagarConMercadoPago(mp(ResultadoPagoSimulado.RECHAZADO));

            assertThat(r.resultado()).isEqualTo(ResultadoPagoSimulado.RECHAZADO);
            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            assertThat(turno.getMetodoPago()).isNull();
            assertThat(r.mensaje()).contains("10:10");
            verificarSinEfectos();
        }

        @Test
        void bloqueoQueVenceEnEsteMismoInstanteSigueVigente() {
            turno.setBloqueoExpiraEn(AHORA);
            when(clienteNegocioRepository.existsById(any())).thenReturn(true);

            PagoResponse r = service.pagarConMercadoPago(mp(ResultadoPagoSimulado.APROBADO));

            assertThat(r.turno().estado()).isEqualTo(EstadoTurno.CONFIRMADO);
        }

        @Test
        void bloqueoVencidoPorUnSegundoLanzaBloqueoExpirado() {
            turno.setBloqueoExpiraEn(AHORA.minusSeconds(1));

            assertThatThrownBy(() -> service.pagarConMercadoPago(mp(ResultadoPagoSimulado.APROBADO)))
                    .isInstanceOf(BloqueoExpiradoException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(BloqueoExpiradoException.CODIGO);
            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            verificarSinEfectos();
        }

        @Test
        void bloqueoVencidoTambienRechazaElIntentoRechazado() {
            turno.setBloqueoExpiraEn(AHORA.minusMinutes(1));

            assertThatThrownBy(() -> service.pagarConMercadoPago(mp(ResultadoPagoSimulado.RECHAZADO)))
                    .isInstanceOf(BloqueoExpiradoException.class);
            verificarSinEfectos();
        }

        @Test
        void turnoDeOtroClienteResponde404SinEfectos() {
            UUID ajeno = UUID.randomUUID();
            when(turnoRepository.bloquearDeCliente(ajeno, cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.pagarConMercadoPago(new PagoMercadoPagoRequest(ajeno,
                    ResultadoPagoSimulado.APROBADO))).isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEfectos();
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = "PENDIENTE_PAGO", mode = EnumSource.Mode.EXCLUDE)
        void turnoQueNoEstaPendienteDePagoSeRechaza(EstadoTurno estado) {
            turno.setEstado(estado);

            assertThatThrownBy(() -> service.pagarConMercadoPago(mp(ResultadoPagoSimulado.APROBADO)))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(PagoSimuladoService.CODIGO_TURNO_NO_PENDIENTE_PAGO);
            assertThat(turno.getEstado()).isEqualTo(estado);
            verificarSinEfectos();
        }

        @Test
        void negocioDeshabilitadoDuranteElCheckoutRechazaElPago() {
            negocio.setEstado(EstadoNegocio.DESHABILITADO);

            assertThatThrownBy(() -> service.pagarConMercadoPago(mp(ResultadoPagoSimulado.APROBADO)))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(TurnoService.CODIGO_NEGOCIO_NO_DISPONIBLE);
            verificarSinEfectos();
        }
    }

    @Nested
    class Transferencia {

        @BeforeEach
        void cuentaDelNegocio() {
            negocio.setCbuAlias("ESTETICA.BELGRANO.MP");
        }

        @Test
        void negocioSinCbuNiAliasRechazaElComprobanteSinConfirmar() {
            negocio.setCbu(null);
            negocio.setCbuAlias("  ");

            assertThatThrownBy(() -> service.registrarComprobanteTransferencia(comprobante("c.pdf", null)))
                    .isInstanceOf(ConflictoException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(PagoSimuladoService.CODIGO_TRANSFERENCIA_NO_DISPONIBLE);
            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            assertThat(turno.getComprobanteUrl()).isNull();
            verifyNoInteractions(notificacionService);
        }

        @Test
        void comprobanteConfirmaYGuardaLaReferenciaDelArchivo() {
            when(clienteNegocioRepository.existsById(any())).thenReturn(false);

            PagoResponse r = service.registrarComprobanteTransferencia(comprobante("comprobante.pdf", "application/pdf"));

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            assertThat(turno.getMetodoPago()).isEqualTo(MetodoPago.TRANSFERENCIA);
            assertThat(turno.getComprobanteUrl()).isEqualTo("simulado://comprobantes/TRN-ABC234/comprobante.pdf");
            verify(turnoRepository).save(turno);
            verify(clienteNegocioRepository).save(any(ClienteNegocio.class));
            verify(notificacionService).enviarConfirmacion(turno);
            assertThat(r.resultado()).isEqualTo(ResultadoPagoSimulado.APROBADO);
            assertThat(r.turno().comprobanteUrl()).isEqualTo(turno.getComprobanteUrl());
        }

        @Test
        void nombreConRutaYCaracteresEspecialesSeSanitiza() {
            when(clienteNegocioRepository.existsById(any())).thenReturn(true);

            service.registrarComprobanteTransferencia(comprobante("C:\\Users\\juan\\mi comprobante (1).JPG", null));

            assertThat(turno.getComprobanteUrl()).isEqualTo("simulado://comprobantes/TRN-ABC234/mi_comprobante__1_.JPG");
        }

        @Test
        void bloqueoVencidoRechazaElComprobante() {
            turno.setBloqueoExpiraEn(AHORA.minusSeconds(1));

            assertThatThrownBy(() -> service.registrarComprobanteTransferencia(comprobante("c.pdf", null)))
                    .isInstanceOf(BloqueoExpiradoException.class);
            assertThat(turno.getComprobanteUrl()).isNull();
            verificarSinEfectos();
        }

        @Test
        void turnoDeOtroClienteResponde404() {
            UUID ajeno = UUID.randomUUID();
            when(turnoRepository.bloquearDeCliente(ajeno, cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.registrarComprobanteTransferencia(
                    new ComprobanteTransferenciaRequest(ajeno, "c.pdf", null)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSinEfectos();
        }

        @ParameterizedTest
        @ValueSource(strings = {"comprobante.exe", "comprobante", "comprobante.pdf.zip", "   "})
        void extensionNoPermitidaEsSolicitudInvalidaSinTocarElTurno(String nombre) {
            assertThatThrownBy(() -> service.registrarComprobanteTransferencia(comprobante(nombre, null)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(PagoSimuladoService.CODIGO_COMPROBANTE_INVALIDO);
            verify(turnoRepository, never()).bloquearDeCliente(any(), any());
            verificarSinEfectos();
        }

        @Test
        void tipoDeContenidoNoPermitidoEsSolicitudInvalida() {
            assertThatThrownBy(() -> service.registrarComprobanteTransferencia(comprobante("c.pdf", "text/html")))
                    .isInstanceOf(SolicitudInvalidaException.class);
            verificarSinEfectos();
        }

        @Test
        void nombreMuyLargoSeRecortaConservandoLaExtension() {
            String largo = "a".repeat(300) + ".png";
            String seguro = PagoSimuladoService.validarArchivo(largo, "image/png");
            assertThat(seguro).hasSize(PagoSimuladoService.MAX_NOMBRE_ARCHIVO).endsWith(".png");
        }

        @Test
        void nombreNuloEsSolicitudInvalida() {
            assertThatThrownBy(() -> PagoSimuladoService.validarArchivo(null, null))
                    .isInstanceOf(SolicitudInvalidaException.class);
        }
    }

    @Nested
    class DatosTransferencia {

        @BeforeEach
        void cuentaDelNegocio() {
            negocio.setCbu("0000003100045892104412");
            negocio.setCbuAlias("ESTETICA.BELGRANO.MP");
        }

        private void verificarSoloLectura() {
            verify(turnoRepository, never()).save(any());
            verify(turnoRepository, never()).bloquearDeCliente(any(), any());
            verify(clienteNegocioRepository, never()).save(any());
            verifyNoInteractions(notificacionService);
        }

        @Test
        void titularConBloqueoVigenteRecibeCbuAliasNegocioYMontoSinModificarElTurno() {
            DatosTransferenciaResponse r = service.datosTransferencia(turno.getId());

            assertThat(r.turnoId()).isEqualTo(turno.getId());
            assertThat(r.codigoReserva()).isEqualTo("TRN-ABC234");
            assertThat(r.negocioNombre()).isEqualTo(negocio.getNombre());
            assertThat(r.cbu()).isEqualTo("0000003100045892104412");
            assertThat(r.cbuAlias()).isEqualTo("ESTETICA.BELGRANO.MP");
            assertThat(r.montoArs()).isEqualByComparingTo(new BigDecimal("15000.00"));
            assertThat(r.bloqueoExpiraEn()).isEqualTo(AHORA.plusMinutes(10));
            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            assertThat(turno.getBloqueoExpiraEn()).isEqualTo(AHORA.plusMinutes(10));
            verificarSoloLectura();
        }

        @Test
        void soloAliasAlcanzaYElCbuVieneNulo() {
            negocio.setCbu(null);

            DatosTransferenciaResponse r = service.datosTransferencia(turno.getId());

            assertThat(r.cbu()).isNull();
            assertThat(r.cbuAlias()).isEqualTo("ESTETICA.BELGRANO.MP");
        }

        @Test
        void soloCbuAlcanzaYUnAliasEnBlancoVieneNulo() {
            negocio.setCbuAlias("   ");

            DatosTransferenciaResponse r = service.datosTransferencia(turno.getId());

            assertThat(r.cbu()).isEqualTo("0000003100045892104412");
            assertThat(r.cbuAlias()).isNull();
        }

        @Test
        void turnoDeOtroClienteOInexistenteResponde404() {
            UUID ajeno = UUID.randomUUID();
            when(turnoRepository.findConDetalleByIdAndClienteId(ajeno, cliente.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.datosTransferencia(ajeno))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verificarSoloLectura();
        }

        @Test
        void bloqueoVencidoLanzaElMismoErrorQueElPago() {
            turno.setBloqueoExpiraEn(AHORA.minusSeconds(1));

            assertThatThrownBy(() -> service.datosTransferencia(turno.getId()))
                    .isInstanceOf(BloqueoExpiradoException.class)
                    .extracting(e -> ((MiloException) e).getCodigo()).isEqualTo(BloqueoExpiradoException.CODIGO);
            verificarSoloLectura();
        }

        @Test
        void bloqueoQueVenceEnEsteMismoInstanteSigueVigente() {
            turno.setBloqueoExpiraEn(AHORA);

            assertThat(service.datosTransferencia(turno.getId()).cbuAlias()).isEqualTo("ESTETICA.BELGRANO.MP");
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = "PENDIENTE_PAGO", mode = EnumSource.Mode.EXCLUDE)
        void turnoQueNoEstaPendienteDePagoSeRechazaComoEnElPago(EstadoTurno estado) {
            turno.setEstado(estado);

            assertThatThrownBy(() -> service.datosTransferencia(turno.getId()))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(PagoSimuladoService.CODIGO_TURNO_NO_PENDIENTE_PAGO);
            verificarSoloLectura();
        }

        @Test
        void negocioDeshabilitadoRechazaComoEnElPago() {
            negocio.setEstado(EstadoNegocio.DESHABILITADO);

            assertThatThrownBy(() -> service.datosTransferencia(turno.getId()))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting(e -> ((MiloException) e).getCodigo())
                    .isEqualTo(TurnoService.CODIGO_NEGOCIO_NO_DISPONIBLE);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "   "})
        void negocioSinCbuNiAliasResponde409TransferenciaNoDisponible(String vacio) {
            negocio.setCbu(vacio);
            negocio.setCbuAlias(vacio);

            assertThatThrownBy(() -> service.datosTransferencia(turno.getId()))
                    .isInstanceOf(ConflictoException.class)
                    .satisfies(e -> {
                        MiloException me = (MiloException) e;
                        assertThat(me.getCodigo()).isEqualTo(PagoSimuladoService.CODIGO_TRANSFERENCIA_NO_DISPONIBLE);
                        assertThat(me.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    });
            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.PENDIENTE_PAGO);
            verificarSoloLectura();
        }

        @Test
        void bloqueoVencidoTienePrioridadSobreLaFaltaDeDatos() {
            negocio.setCbu(null);
            negocio.setCbuAlias(null);
            turno.setBloqueoExpiraEn(AHORA.minusMinutes(1));

            assertThatThrownBy(() -> service.datosTransferencia(turno.getId()))
                    .isInstanceOf(BloqueoExpiradoException.class);
        }
    }
}
