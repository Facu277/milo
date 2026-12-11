package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.ClienteNegocio;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.cliente.ClienteCarteraDetalleResponse;
import com.milo.dto.cliente.ClienteCarteraResponse;
import com.milo.dto.cliente.NotasInternasRequest;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.projection.ResumenTurnosCliente;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CarteraClienteServiceTest {

    @Mock
    private ClienteNegocioRepository clienteNegocioRepository;
    @Mock
    private TurnoRepository turnoRepository;
    @Mock
    private AuthContext authContext;

    private CarteraClienteService service;
    private Negocio negocio;

    @BeforeEach
    void setUp() {
        service = new CarteraClienteService(clienteNegocioRepository, turnoRepository, authContext);
        negocio = Fixtures.negocio(true);
        lenient().when(authContext.negocioIdActual()).thenReturn(negocio.getId());
    }

    private static ResumenTurnosCliente resumen(UUID clienteId, long total, LocalDate ultimo) {
        return new ResumenTurnosCliente() {
            public UUID getClienteId() {
                return clienteId;
            }

            public Long getTotalTurnos() {
                return total;
            }

            public LocalDate getUltimoTurno() {
                return ultimo;
            }
        };
    }

    // ------------------------------------------------------------------
    // listar
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("listar")
    class Listar {

        @Test
        void debeListarSoloLaCarteraDelNegocioDelTokenConSuResumen() {
            Cliente juan = Fixtures.cliente("Juan Perez", false);
            Cliente sinTurnos = Fixtures.cliente("Sofia Lopez", false);
            when(turnoRepository.resumirPorCliente(negocio.getId()))
                    .thenReturn(List.of(resumen(juan.getId(), 3, LocalDate.of(2026, 11, 20))));
            when(clienteNegocioRepository.findCarteraDeNegocio(negocio.getId())).thenReturn(List.of(
                    Fixtures.vinculo(juan, negocio, "Prefiere turnos a la mañana"),
                    Fixtures.vinculo(sinTurnos, negocio, null)));

            List<ClienteCarteraResponse> r = service.listar();

            assertThat(r).hasSize(2);
            ClienteCarteraResponse rj = r.get(0);
            assertThat(rj.nombreCompleto()).isEqualTo("Juan Perez");
            assertThat(rj.email()).isEqualTo(juan.getEmail());
            assertThat(rj.telefono()).isEqualTo(juan.getTelefono());
            assertThat(rj.totalTurnos()).isEqualTo(3);
            assertThat(rj.ultimoTurno()).isEqualTo(LocalDate.of(2026, 11, 20));
            assertThat(rj.notasInternas()).isEqualTo("Prefiere turnos a la mañana");
            assertThat(r.get(1).totalTurnos()).isZero();
            assertThat(r.get(1).ultimoTurno()).isNull();
            verify(clienteNegocioRepository).findCarteraDeNegocio(negocio.getId());
            verify(turnoRepository).resumirPorCliente(negocio.getId());
        }

        @Test
        void clienteAnonimizadoNoExponeDatosPersonalesNiNotas() {
            Cliente anon = Fixtures.cliente("Usuario Anonimizado", true);
            anon.setEmail("anon_" + anon.getId() + "@milo.local");
            anon.setTelefono("0000000000");
            when(turnoRepository.resumirPorCliente(negocio.getId())).thenReturn(List.of());
            when(clienteNegocioRepository.findCarteraDeNegocio(negocio.getId()))
                    .thenReturn(List.of(Fixtures.vinculo(anon, negocio, "nota previa a la supresión")));

            ClienteCarteraResponse r = service.listar().get(0);

            assertThat(r.anonimizado()).isTrue();
            assertThat(r.nombreCompleto()).isEqualTo(CarteraClienteService.NOMBRE_ANONIMIZADO)
                    .isEqualTo("Usuario Anonimizado");
            assertThat(r.email()).isNull();
            assertThat(r.telefono()).isNull();
            assertThat(r.notasInternas()).isNull();
        }
    }

    // ------------------------------------------------------------------
    // obtener
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("obtener")
    class Obtener {

        @Test
        void debeDevolverDetalleConHistorialSoloDelNegocio() {
            Cliente juan = Fixtures.cliente("Juan Perez", false);
            ClienteNegocio vinculo = Fixtures.vinculo(juan, negocio, null);
            UsuarioNegocio empleado = Fixtures.usuario(negocio, "Martin Diaz", RolSistema.EMPLEADO);
            Servicio servicio = Fixtures.servicio(negocio, "Corte", 30);
            Turno t = Fixtures.turno(negocio, empleado, servicio, LocalDate.of(2026, 11, 20), "10:00", "10:30",
                    EstadoTurno.CANCELADO);
            t.setCliente(juan);
            t.setMetodoPago(MetodoPago.MERCADO_PAGO);
            t.setCanceladoPor(CanceladoPor.EMPLEADO);
            t.setMotivoCancelacion("Emergencia");
            t.setReembolsado(true);
            when(clienteNegocioRepository.findEnCartera(negocio.getId(), juan.getId())).thenReturn(Optional.of(vinculo));
            when(turnoRepository.findHistorialDeCliente(negocio.getId(), juan.getId())).thenReturn(List.of(t));
            when(turnoRepository.resumirPorCliente(negocio.getId())).thenReturn(List.of(
                    resumen(UUID.randomUUID(), 9, LocalDate.of(2026, 1, 1)),
                    resumen(juan.getId(), 1, LocalDate.of(2026, 11, 20))));

            ClienteCarteraDetalleResponse r = service.obtener(juan.getId());

            assertThat(r.cliente().totalTurnos()).isEqualTo(1);
            assertThat(r.historial()).singleElement().satisfies(h -> {
                assertThat(h.turnoId()).isEqualTo(t.getId());
                assertThat(h.servicioNombre()).isEqualTo("Corte");
                assertThat(h.empleadoNombre()).isEqualTo("Martin Diaz");
                assertThat(h.estado()).isEqualTo(EstadoTurno.CANCELADO);
                assertThat(h.canceladoPor()).isEqualTo(CanceladoPor.EMPLEADO);
                assertThat(h.reembolsado()).isTrue();
            });
        }

        @Test
        void aislamientoMultiTenantClienteFueraDeLaCarteraEsNoEncontrado() {
            UUID clienteDeOtroNegocio = UUID.randomUUID();
            when(clienteNegocioRepository.findEnCartera(negocio.getId(), clienteDeOtroNegocio))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.obtener(clienteDeOtroNegocio))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(turnoRepository, never()).findHistorialDeCliente(any(), any());
        }
    }

    // ------------------------------------------------------------------
    // actualizarNotas
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("actualizarNotas")
    class Notas {

        @Test
        void debeGuardarNotasRecortadas() {
            Cliente juan = Fixtures.cliente("Juan Perez", false);
            ClienteNegocio vinculo = Fixtures.vinculo(juan, negocio, null);
            when(clienteNegocioRepository.findEnCartera(negocio.getId(), juan.getId())).thenReturn(Optional.of(vinculo));
            when(clienteNegocioRepository.save(any(ClienteNegocio.class))).thenAnswer(inv -> inv.getArgument(0));
            when(turnoRepository.findHistorialDeCliente(negocio.getId(), juan.getId())).thenReturn(List.of());
            when(turnoRepository.resumirPorCliente(negocio.getId())).thenReturn(List.of());

            ClienteCarteraDetalleResponse r = service.actualizarNotas(juan.getId(),
                    new NotasInternasRequest("  Alergia a la lavanda  "));

            ArgumentCaptor<ClienteNegocio> captor = ArgumentCaptor.forClass(ClienteNegocio.class);
            verify(clienteNegocioRepository).save(captor.capture());
            assertThat(captor.getValue().getNotasInternas()).isEqualTo("Alergia a la lavanda");
            assertThat(r.cliente().notasInternas()).isEqualTo("Alergia a la lavanda");
        }

        @Test
        void notasVaciasBorranLasExistentes() {
            Cliente juan = Fixtures.cliente("Juan Perez", false);
            ClienteNegocio vinculo = Fixtures.vinculo(juan, negocio, "vieja");
            when(clienteNegocioRepository.findEnCartera(negocio.getId(), juan.getId())).thenReturn(Optional.of(vinculo));
            when(clienteNegocioRepository.save(any(ClienteNegocio.class))).thenAnswer(inv -> inv.getArgument(0));

            service.actualizarNotas(juan.getId(), new NotasInternasRequest("   "));

            assertThat(vinculo.getNotasInternas()).isNull();
        }

        @Test
        void clienteAnonimizadoNoAdmiteNotasYNoSeGuarda() {
            Cliente anon = Fixtures.cliente("Usuario Anonimizado", true);
            ClienteNegocio vinculo = Fixtures.vinculo(anon, negocio, null);
            when(clienteNegocioRepository.findEnCartera(negocio.getId(), anon.getId())).thenReturn(Optional.of(vinculo));

            assertThatThrownBy(() -> service.actualizarNotas(anon.getId(), new NotasInternasRequest("nota")))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting("codigo").isEqualTo(CarteraClienteService.CODIGO_CLIENTE_ANONIMIZADO);
            assertThat(vinculo.getNotasInternas()).isNull();
            verify(clienteNegocioRepository, never()).save(any());
        }

        @Test
        void aislamientoMultiTenantNotasSobreClienteDeOtroNegocioEsNoEncontradoSinEscrituras() {
            UUID ajeno = UUID.randomUUID();
            when(clienteNegocioRepository.findEnCartera(negocio.getId(), ajeno)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.actualizarNotas(ajeno, new NotasInternasRequest("nota")))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(clienteNegocioRepository, never()).save(any());
        }
    }
}
