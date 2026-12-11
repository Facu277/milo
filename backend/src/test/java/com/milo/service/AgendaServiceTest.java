package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.AgendaEmpleado;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.agenda.AgendaFranjaRequest;
import com.milo.dto.agenda.AgendaFranjaResponse;
import com.milo.dto.agenda.DisponibilidadResponse;
import com.milo.dto.agenda.SlotDisponibleResponse;
import com.milo.dto.empleado.ServicioAsignadoResponse;
import com.milo.exception.ConflictoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.AgendaEmpleadoRepository;
import com.milo.repository.EmpleadoServicioRepository;
import com.milo.repository.NegocioRepository;
import com.milo.repository.ServicioRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Collection;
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
import org.springframework.data.jpa.repository.Query;

@ExtendWith(MockitoExtension.class)
class AgendaServiceTest {

    /** "Hoy" para los tests: jueves 10/12/2026 09:00 (hora de Argentina). */
    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);
    private static final Clock CLOCK = Fixtures.clockEn(HOY, LocalTime.of(9, 0));
    /** Lunes futuro. */
    private static final LocalDate LUNES = LocalDate.of(2026, 12, 14);
    private static final int DIA_LUNES = 1;

    @Mock
    private AgendaEmpleadoRepository agendaRepository;
    @Mock
    private EmpleadoServicioRepository empleadoServicioRepository;
    @Mock
    private ServicioRepository servicioRepository;
    @Mock
    private UsuarioNegocioRepository usuarioNegocioRepository;
    @Mock
    private NegocioRepository negocioRepository;
    @Mock
    private TurnoRepository turnoRepository;
    @Mock
    private NegocioService negocioService;
    @Mock
    private AuthContext authContext;

    private AgendaService service;
    private Negocio negocio;
    private UsuarioNegocio empleado;
    private UsuarioNegocio companero;
    private Servicio servicio;

    @BeforeEach
    void setUp() {
        service = conClock(CLOCK);
        negocio = Fixtures.negocio(true);
        empleado = Fixtures.usuario(negocio, "Martin Diaz", RolSistema.EMPLEADO);
        companero = Fixtures.usuario(negocio, "Ana Ruiz", RolSistema.EMPLEADO);
        servicio = Fixtures.servicio(negocio, "Corte", 60);
        lenient().when(authContext.negocioIdActual()).thenReturn(negocio.getId());
        lenient().when(authContext.usuarioActual()).thenReturn(Fixtures.autenticado(empleado));
        lenient().when(negocioRepository.findById(negocio.getId())).thenReturn(Optional.of(negocio));
        lenient().when(usuarioNegocioRepository.findByIdAndNegocioId(empleado.getId(), negocio.getId()))
                .thenReturn(Optional.of(empleado));
        lenient().when(agendaRepository.save(any(AgendaEmpleado.class))).thenAnswer(inv -> {
            AgendaEmpleado a = inv.getArgument(0);
            if (a.getId() == null) {
                a.setId(UUID.randomUUID());
            }
            return a;
        });
    }

    private AgendaService conClock(Clock clock) {
        return new AgendaService(agendaRepository, empleadoServicioRepository, servicioRepository,
                usuarioNegocioRepository, negocioRepository, turnoRepository, negocioService, authContext, clock);
    }

    private static AgendaFranjaRequest req(UUID servicioId, String inicio, String fin, Integer intervalo,
            Integer duracionPersonalizada) {
        return new AgendaFranjaRequest(servicioId, DIA_LUNES, LocalTime.parse(inicio), LocalTime.parse(fin),
                intervalo, duracionPersonalizada);
    }

    private void stubServicioHabilitado(Servicio s) {
        when(servicioRepository.findByIdAndNegocioId(s.getId(), negocio.getId())).thenReturn(Optional.of(s));
        when(empleadoServicioRepository.existeHabilitacion(negocio.getId(), empleado.getId(), s.getId()))
                .thenReturn(true);
    }

    private void stubFranjasExistentes(AgendaEmpleado... franjas) {
        when(agendaRepository.findByNegocioIdAndEmpleadoIdAndDiaSemana(negocio.getId(), empleado.getId(), DIA_LUNES))
                .thenReturn(List.of(franjas));
    }

    // ==================================================================
    // Alta / edición de franjas
    // ==================================================================

    @Nested
    @DisplayName("Validación de franjas")
    class ValidacionFranjas {

        @Test
        void debeCrearFranjaPropiaConServicioHabilitadoEIntervaloPorDefectoCero() {
            stubServicioHabilitado(servicio);
            stubFranjasExistentes();

            AgendaFranjaResponse r = service.crearFranjaPropia(req(servicio.getId(), "09:00", "13:00", null, null));

            ArgumentCaptor<AgendaEmpleado> captor = ArgumentCaptor.forClass(AgendaEmpleado.class);
            verify(agendaRepository).save(captor.capture());
            AgendaEmpleado a = captor.getValue();
            assertThat(a.getNegocio()).isSameAs(negocio);
            assertThat(a.getEmpleado()).isSameAs(empleado);
            assertThat(a.getServicio()).isSameAs(servicio);
            assertThat(a.getDiaSemana()).isEqualTo(DIA_LUNES);
            assertThat(a.getIntervaloMinutos()).isZero();
            assertThat(r.duracionEfectivaMinutos()).isEqualTo(60);
            assertThat(r.servicioNombre()).isEqualTo("Corte");
        }

        @Test
        void debeRechazarHoraFinIgualAHoraInicio() {
            assertThatThrownBy(() -> service.crearFranjaPropia(req(null, "09:00", "09:00", 0, null)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(AgendaService.CODIGO_HORARIO_INVALIDO);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void debeRechazarHoraFinAnteriorAHoraInicio() {
            assertThatThrownBy(() -> service.crearFranjaPropia(req(null, "13:00", "09:00", 0, null)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(AgendaService.CODIGO_HORARIO_INVALIDO);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void aislamientoMultiTenantServicioDeOtroNegocioEsNoEncontrado() {
            UUID ajeno = UUID.randomUUID();
            when(servicioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.crearFranjaPropia(req(ajeno, "09:00", "13:00", 0, null)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void debeRechazarServicioInactivo() {
            servicio.setActivo(false);
            when(servicioRepository.findByIdAndNegocioId(servicio.getId(), negocio.getId()))
                    .thenReturn(Optional.of(servicio));

            assertThatThrownBy(() -> service.crearFranjaPropia(req(servicio.getId(), "09:00", "13:00", 0, null)))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting("codigo").isEqualTo(AgendaService.CODIGO_SERVICIO_INACTIVO);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void debeRechazarServicioNoHabilitadoEnEmpleadoServicio() {
            when(servicioRepository.findByIdAndNegocioId(servicio.getId(), negocio.getId()))
                    .thenReturn(Optional.of(servicio));
            when(empleadoServicioRepository.existeHabilitacion(negocio.getId(), empleado.getId(), servicio.getId()))
                    .thenReturn(false);

            assertThatThrownBy(() -> service.crearFranjaPropia(req(servicio.getId(), "09:00", "13:00", 0, null)))
                    .isInstanceOf(ReglaNegocioException.class)
                    .extracting("codigo").isEqualTo(AgendaService.CODIGO_SERVICIO_NO_HABILITADO);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void modoFlexibleExigeServicio() {
            negocio.setDuracionDefinidaPorAdmin(false);

            assertThatThrownBy(() -> service.crearFranjaPropia(req(null, "09:00", "13:00", 0, 45)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(AgendaService.CODIGO_SERVICIO_REQUERIDO);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void modoFlexibleExigeDuracionPersonalizada() {
            negocio.setDuracionDefinidaPorAdmin(false);
            stubServicioHabilitado(servicio);

            assertThatThrownBy(() -> service.crearFranjaPropia(req(servicio.getId(), "09:00", "13:00", 0, null)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(AgendaService.CODIGO_DURACION_PERSONALIZADA_REQUERIDA);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void modoFlexibleGuardaDuracionPersonalizadaComoEfectiva() {
            negocio.setDuracionDefinidaPorAdmin(false);
            stubServicioHabilitado(servicio);
            stubFranjasExistentes();

            AgendaFranjaResponse r = service.crearFranjaPropia(req(servicio.getId(), "09:00", "13:00", 10, 45));

            assertThat(r.duracionPersonalizadaMinutos()).isEqualTo(45);
            assertThat(r.duracionEfectivaMinutos()).isEqualTo(45);
            assertThat(r.intervaloMinutos()).isEqualTo(10);
        }

        @Test
        void modoFijoRechazaFranjaMasCortaQueLaDuracionDelServicio() {
            stubServicioHabilitado(servicio);

            assertThatThrownBy(() -> service.crearFranjaPropia(req(servicio.getId(), "09:00", "09:59", 0, null)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(AgendaService.CODIGO_FRANJA_MENOR_A_DURACION);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void modoFlexibleRechazaFranjaMasCortaQueLaDuracionPersonalizada() {
            negocio.setDuracionDefinidaPorAdmin(false);
            stubServicioHabilitado(servicio);

            assertThatThrownBy(() -> service.crearFranjaPropia(req(servicio.getId(), "09:00", "10:00", 0, 90)))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .extracting("codigo").isEqualTo(AgendaService.CODIGO_FRANJA_MENOR_A_DURACION);
        }

        @Test
        void bordeFranjaExactamenteIgualALaDuracionEsValida() {
            stubServicioHabilitado(servicio);
            stubFranjasExistentes();

            assertThat(service.crearFranjaPropia(req(servicio.getId(), "09:00", "10:00", 0, null))).isNotNull();
        }

        @Test
        void modoFijoFranjaGenericaSinServicioNoValidaDuracion() {
            stubFranjasExistentes();

            AgendaFranjaResponse r = service.crearFranjaPropia(req(null, "09:00", "09:15", 0, null));

            assertThat(r.servicioId()).isNull();
            assertThat(r.duracionEfectivaMinutos()).isNull();
            verifyNoInteractions(servicioRepository, empleadoServicioRepository);
        }
    }

    @Nested
    @DisplayName("Solapamiento de franjas")
    class Solapamiento {

        @Test
        void debeRechazarSolapamientoConFranjaDelMismoServicioYDia() {
            stubServicioHabilitado(servicio);
            stubFranjasExistentes(Fixtures.franja(negocio, empleado, servicio, DIA_LUNES, "12:00", "16:00", 0, null));

            assertThatThrownBy(() -> service.crearFranjaPropia(req(servicio.getId(), "09:00", "13:00", 0, null)))
                    .isInstanceOf(ConflictoException.class)
                    .extracting("codigo").isEqualTo(AgendaService.CODIGO_FRANJA_SOLAPADA);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void debePermitirSolapamientoConFranjaDeOtroServicio() {
            Servicio otro = Fixtures.servicio(negocio, "Color", 60);
            stubServicioHabilitado(servicio);
            stubFranjasExistentes(Fixtures.franja(negocio, empleado, otro, DIA_LUNES, "09:00", "13:00", 0, null));

            assertThat(service.crearFranjaPropia(req(servicio.getId(), "09:00", "13:00", 0, null))).isNotNull();
        }

        @Test
        void franjaGenericaExistenteChocaConCualquierServicio() {
            stubServicioHabilitado(servicio);
            stubFranjasExistentes(Fixtures.franja(negocio, empleado, null, DIA_LUNES, "10:00", "11:00", 0, null));

            assertThatThrownBy(() -> service.crearFranjaPropia(req(servicio.getId(), "09:00", "13:00", 0, null)))
                    .isInstanceOf(ConflictoException.class);
        }

        @Test
        void franjaGenericaNuevaChocaConFranjaDeCualquierServicio() {
            Servicio otro = Fixtures.servicio(negocio, "Color", 60);
            stubFranjasExistentes(Fixtures.franja(negocio, empleado, otro, DIA_LUNES, "12:59", "14:00", 0, null));

            assertThatThrownBy(() -> service.crearFranjaPropia(req(null, "09:00", "13:00", 0, null)))
                    .isInstanceOf(ConflictoException.class);
        }

        @Test
        void bordeFranjasContiguasNoSeSolapan() {
            stubServicioHabilitado(servicio);
            stubFranjasExistentes(
                    Fixtures.franja(negocio, empleado, servicio, DIA_LUNES, "07:00", "09:00", 0, null),
                    Fixtures.franja(negocio, empleado, null, DIA_LUNES, "13:00", "15:00", 0, null));

            assertThat(service.crearFranjaPropia(req(servicio.getId(), "09:00", "13:00", 0, null))).isNotNull();
        }

        @Test
        void alEditarUnaFranjaNoChocaConsigoMisma() {
            AgendaEmpleado existente = Fixtures.franja(negocio, empleado, servicio, DIA_LUNES, "09:00", "13:00", 0,
                    null);
            when(agendaRepository.findByIdAndNegocioId(existente.getId(), negocio.getId()))
                    .thenReturn(Optional.of(existente));
            stubServicioHabilitado(servicio);
            stubFranjasExistentes(existente);

            AgendaFranjaResponse r = service.actualizarFranjaPropia(existente.getId(),
                    req(servicio.getId(), "10:00", "14:00", 5, null));

            assertThat(r.id()).isEqualTo(existente.getId());
            assertThat(r.horaInicio()).isEqualTo(LocalTime.of(10, 0));
            assertThat(r.intervaloMinutos()).isEqualTo(5);
        }
    }

    @Nested
    @DisplayName("Agenda propia (EMPLEADO) y aislamiento")
    class AgendaPropia {

        @Test
        void debeListarMiAgendaConElEmpleadoDelToken() {
            AgendaEmpleado f = Fixtures.franja(negocio, empleado, servicio, DIA_LUNES, "09:00", "13:00", 0, null);
            when(agendaRepository.findDeEmpleado(negocio.getId(), empleado.getId())).thenReturn(List.of(f));

            assertThat(service.listarMiAgenda()).singleElement()
                    .satisfies(r -> assertThat(r.empleadoId()).isEqualTo(empleado.getId()));
        }

        @Test
        void debeListarMisServiciosHabilitados() {
            when(empleadoServicioRepository.findConServicioDeEmpleado(negocio.getId(), empleado.getId()))
                    .thenReturn(List.of(Fixtures.habilitacion(empleado, servicio)));

            assertThat(service.listarMisServicios()).extracting(ServicioAsignadoResponse::servicioId)
                    .containsExactly(servicio.getId());
        }

        @Test
        void editarFranjaDeUnCompaneroEsNoEncontradoSinEscrituras() {
            AgendaEmpleado ajena = Fixtures.franja(negocio, companero, servicio, DIA_LUNES, "09:00", "13:00", 0, null);
            when(agendaRepository.findByIdAndNegocioId(ajena.getId(), negocio.getId())).thenReturn(Optional.of(ajena));

            assertThatThrownBy(() -> service.actualizarFranjaPropia(ajena.getId(),
                    req(servicio.getId(), "09:00", "13:00", 0, null)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void eliminarFranjaDeUnCompaneroEsNoEncontradoSinBorrar() {
            AgendaEmpleado ajena = Fixtures.franja(negocio, companero, servicio, DIA_LUNES, "09:00", "13:00", 0, null);
            when(agendaRepository.findByIdAndNegocioId(ajena.getId(), negocio.getId())).thenReturn(Optional.of(ajena));

            assertThatThrownBy(() -> service.eliminarFranjaPropia(ajena.getId()))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(agendaRepository, never()).delete(any());
        }

        @Test
        void aislamientoMultiTenantEliminarFranjaDeOtroNegocioEsNoEncontradoSinBorrar() {
            UUID ajena = UUID.randomUUID();
            when(agendaRepository.findByIdAndNegocioId(ajena, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.eliminarFranjaPropia(ajena))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(agendaRepository, never()).delete(any());
        }

        @Test
        void debeEliminarFranjaPropia() {
            AgendaEmpleado propia = Fixtures.franja(negocio, empleado, servicio, DIA_LUNES, "09:00", "13:00", 0, null);
            when(agendaRepository.findByIdAndNegocioId(propia.getId(), negocio.getId()))
                    .thenReturn(Optional.of(propia));

            service.eliminarFranjaPropia(propia.getId());

            verify(agendaRepository).delete(propia);
        }
    }

    @Nested
    @DisplayName("Agendas del negocio (ADMIN) y aislamiento")
    class AgendaAdmin {

        @Test
        void debeListarTodasLasFranjasDelNegocioSinFiltroDeEmpleado() {
            when(agendaRepository.findDeNegocio(negocio.getId())).thenReturn(List.of());

            assertThat(service.listarAgendasNegocio(null)).isEmpty();
            verify(agendaRepository, never()).findDeEmpleado(any(), any());
        }

        @Test
        void debeListarFranjasDeUnEmpleadoDelNegocio() {
            when(agendaRepository.findDeEmpleado(negocio.getId(), empleado.getId())).thenReturn(List.of());

            assertThat(service.listarAgendasNegocio(empleado.getId())).isEmpty();
        }

        @Test
        void aislamientoMultiTenantListarAgendaDeEmpleadoAjenoEsNoEncontrado() {
            UUID ajeno = UUID.randomUUID();
            when(usuarioNegocioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listarAgendasNegocio(ajeno))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(agendaRepository, never()).findDeEmpleado(any(), any());
        }

        @Test
        void adminCreaFranjaParaEmpleadoDelNegocio() {
            stubServicioHabilitado(servicio);
            stubFranjasExistentes();

            AgendaFranjaResponse r = service.crearFranjaAdmin(empleado.getId(),
                    req(servicio.getId(), "14:00", "18:00", 0, null));

            assertThat(r.empleadoId()).isEqualTo(empleado.getId());
        }

        @Test
        void aislamientoMultiTenantAdminNoCreaFranjaParaEmpleadoDeOtroNegocio() {
            UUID ajeno = UUID.randomUUID();
            when(usuarioNegocioRepository.findByIdAndNegocioId(ajeno, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.crearFranjaAdmin(ajeno, req(null, "09:00", "13:00", 0, null)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void adminEditaFranjaDeCualquierEmpleadoDelNegocio() {
            AgendaEmpleado f = Fixtures.franja(negocio, empleado, servicio, DIA_LUNES, "09:00", "13:00", 0, null);
            when(agendaRepository.findByIdAndNegocioId(f.getId(), negocio.getId())).thenReturn(Optional.of(f));
            stubServicioHabilitado(servicio);
            stubFranjasExistentes(f);

            assertThat(service.actualizarFranjaAdmin(f.getId(), req(servicio.getId(), "09:00", "12:00", 0, null))
                    .horaFin()).isEqualTo(LocalTime.of(12, 0));
        }

        @Test
        void aislamientoMultiTenantAdminNoEditaFranjaDeOtroNegocio() {
            UUID ajena = UUID.randomUUID();
            when(agendaRepository.findByIdAndNegocioId(ajena, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.actualizarFranjaAdmin(ajena, req(null, "09:00", "13:00", 0, null)))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(agendaRepository, never()).save(any());
        }

        @Test
        void adminEliminaFranjaDelNegocio() {
            AgendaEmpleado f = Fixtures.franja(negocio, companero, servicio, DIA_LUNES, "09:00", "13:00", 0, null);
            when(agendaRepository.findByIdAndNegocioId(f.getId(), negocio.getId())).thenReturn(Optional.of(f));

            service.eliminarFranjaAdmin(f.getId());

            verify(agendaRepository).delete(f);
        }

        @Test
        void aislamientoMultiTenantAdminNoEliminaFranjaDeOtroNegocio() {
            UUID ajena = UUID.randomUUID();
            when(agendaRepository.findByIdAndNegocioId(ajena, negocio.getId())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.eliminarFranjaAdmin(ajena))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verify(agendaRepository, never()).delete(any());
        }
    }

    // ==================================================================
    // Disponibilidad
    // ==================================================================

    @Nested
    @DisplayName("calcularDisponibilidad")
    class Disponibilidad {

        private void stubBase(List<UsuarioNegocio> prestadores) {
            when(negocioService.buscarHabilitado(negocio.getId())).thenReturn(negocio);
            when(servicioRepository.findByIdAndNegocioIdAndActivoTrue(servicio.getId(), negocio.getId()))
                    .thenReturn(Optional.of(servicio));
            when(usuarioNegocioRepository.findPrestadoresActivos(negocio.getId(), servicio.getId()))
                    .thenReturn(prestadores);
        }

        private void stubFranjas(LocalDate fecha, AgendaEmpleado... franjas) {
            when(agendaRepository.findAplicables(eq(negocio.getId()), anyCollection(), eq(servicio.getId()),
                    eq(fecha.getDayOfWeek().getValue()))).thenReturn(List.of(franjas));
        }

        private void stubTurnos(Turno... turnos) {
            when(turnoRepository.findBloqueantes(eq(negocio.getId()), anyCollection(), any(LocalDate.class),
                    any(OffsetDateTime.class))).thenReturn(List.of(turnos));
        }

        private List<LocalTime> horas(DisponibilidadResponse r) {
            return r.slots().stream().map(SlotDisponibleResponse::horaInicio).toList();
        }

        private AgendaEmpleado franja(String inicio, String fin, int intervalo, Integer personalizada) {
            return Fixtures.franja(negocio, empleado, servicio, DIA_LUNES, inicio, fin, intervalo, personalizada);
        }

        private Turno turno(String inicio, String fin, EstadoTurno estado) {
            return Fixtures.turno(negocio, empleado, servicio, LUNES, inicio, fin, estado);
        }

        // ---------------- Errores 404 ----------------

        @Test
        void negocioDeshabilitadoONoExistenteEsNoEncontrado() {
            when(negocioService.buscarHabilitado(negocio.getId()))
                    .thenThrow(new RecursoNoEncontradoException("Negocio no encontrado."));

            assertThatThrownBy(() -> service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verifyNoInteractions(servicioRepository, agendaRepository, turnoRepository);
        }

        @Test
        void servicioInactivoODeOtroNegocioEsNoEncontrado() {
            when(negocioService.buscarHabilitado(negocio.getId())).thenReturn(negocio);
            when(servicioRepository.findByIdAndNegocioIdAndActivoTrue(servicio.getId(), negocio.getId()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            verifyNoInteractions(agendaRepository, turnoRepository);
        }

        @Test
        void empleadoQueNoPrestaElServicioEsNoEncontrado() {
            stubBase(List.of(empleado));

            assertThatThrownBy(() -> service.calcularDisponibilidad(negocio.getId(), servicio.getId(),
                    companero.getId(), LUNES)).isInstanceOf(RecursoNoEncontradoException.class);
            verifyNoInteractions(agendaRepository, turnoRepository);
        }

        @Test
        void fechaNulaEsRechazada() {
            assertThatThrownBy(() -> service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, null))
                    .isInstanceOf(NullPointerException.class);
        }

        // ---------------- Vacíos ----------------

        @Test
        void fechaPasadaDevuelveVacioSinConsultarAgendas() {
            stubBase(List.of(empleado));

            DisponibilidadResponse r = service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null,
                    HOY.minusDays(1));

            assertThat(r.slots()).isEmpty();
            assertThat(r.servicioNombre()).isEqualTo("Corte");
            verifyNoInteractions(agendaRepository, turnoRepository);
        }

        @Test
        void sinPrestadoresDevuelveVacio() {
            stubBase(List.of());

            assertThat(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES).slots())
                    .isEmpty();
            verifyNoInteractions(agendaRepository, turnoRepository);
        }

        @Test
        void sinFranjasEseDiaDevuelveVacio() {
            stubBase(List.of(empleado));
            stubFranjas(LUNES);

            assertThat(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES).slots())
                    .isEmpty();
            verifyNoInteractions(turnoRepository);
        }

        // ---------------- Regla de duración dual ----------------

        @Test
        void duracionFijaPorAdminUsaDuracionDelServicioEIgnoraLaPersonalizada() {
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, 30));
            stubTurnos();

            DisponibilidadResponse r = service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES);

            assertThat(horas(r)).containsExactly(LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0));
            assertThat(r.slots()).allSatisfy(s -> assertThat(s.duracionMinutos()).isEqualTo(60));
            assertThat(r.slots().get(2).horaFin()).isEqualTo(LocalTime.of(12, 0));
        }

        @Test
        void duracionFlexibleUsaDuracionPersonalizadaDeLaFranjaEIgnoraLaDelServicio() {
            negocio.setDuracionDefinidaPorAdmin(false);
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, 45));
            stubTurnos();

            DisponibilidadResponse r = service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES);

            assertThat(horas(r)).containsExactly(LocalTime.of(9, 0), LocalTime.of(9, 45), LocalTime.of(10, 30),
                    LocalTime.of(11, 15));
            assertThat(r.slots()).allSatisfy(s -> assertThat(s.duracionMinutos()).isEqualTo(45));
        }

        @Test
        void franjaSinDuracionResolubleSeIgnora() {
            servicio.setDuracionMinutos(null);
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, 45));

            assertThat(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES).slots())
                    .isEmpty();
        }

        @Test
        void resolverDuracionMinutosAplicaLaReglaDual() {
            AgendaEmpleado f = franja("09:00", "12:00", 0, 45);

            assertThat(AgendaService.resolverDuracionMinutos(negocio, servicio, f)).isEqualTo(60);
            negocio.setDuracionDefinidaPorAdmin(false);
            assertThat(AgendaService.resolverDuracionMinutos(negocio, servicio, f)).isEqualTo(45);
        }

        // ---------------- Paso duración + intervalo y bordes de franja ----------------

        @Test
        void slotsSeSeparanPorDuracionMasIntervaloYElUltimoTerminaJustoEnElFinDeLaFranja() {
            servicio.setDuracionMinutos(50);
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "11:50", 10, null));
            stubTurnos();

            DisponibilidadResponse r = service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES);

            assertThat(horas(r)).containsExactly(LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0));
            assertThat(r.slots().get(2).horaFin()).isEqualTo(LocalTime.of(11, 50));
        }

        @Test
        void bordeSlotQueSePasariaUnMinutoDelFinDeFranjaNoSeOfrece() {
            servicio.setDuracionMinutos(50);
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "11:49", 10, null));
            stubTurnos();

            assertThat(horas(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES)))
                    .containsExactly(LocalTime.of(9, 0), LocalTime.of(10, 0));
        }

        // ---------------- Turnos existentes y buffer ----------------

        @Test
        void turnoExistenteBloqueaSuSlotYElBufferSeRespetaExactamente() {
            // franja 09-13, 60 min + 15 de buffer -> 09:00, 10:15, 11:30
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "13:00", 15, null));
            stubTurnos(turno("10:15", "11:15", EstadoTurno.CONFIRMADO));

            assertThat(horas(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES)))
                    .containsExactly(LocalTime.of(9, 0), LocalTime.of(11, 30));
        }

        @Test
        void bufferAntesYDespuesDelTurnoExistenteBloqueaSlotsVecinos() {
            // turno 10:00-10:30: 09:00 termina 10:00 (+15 invade el turno) y 10:15 empieza antes de 10:30+15
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "13:00", 15, null));
            stubTurnos(turno("10:00", "10:30", EstadoTurno.EN_CURSO));

            assertThat(horas(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES)))
                    .containsExactly(LocalTime.of(11, 30));
        }

        @Test
        void sinBufferUnTurnoContiguoNoBloquea() {
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, null));
            stubTurnos(turno("10:00", "11:00", EstadoTurno.CONFIRMADO));

            assertThat(horas(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES)))
                    .containsExactly(LocalTime.of(9, 0), LocalTime.of(11, 0));
        }

        @Test
        void pendientePagoConBloqueoVigenteDevueltoPorElRepositorioBloqueaElSlot() {
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, null));
            Turno pendiente = turno("09:00", "10:00", EstadoTurno.PENDIENTE_PAGO);
            pendiente.setBloqueoExpiraEn(OffsetDateTime.now(CLOCK).plusMinutes(15));
            stubTurnos(pendiente);

            assertThat(horas(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES)))
                    .containsExactly(LocalTime.of(10, 0), LocalTime.of(11, 0));
        }

        @Test
        void consultaTurnosBloqueantesConElInstanteDelClockYSoloLosPrestadoresDelNegocio() {
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, null));
            stubTurnos();

            service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES);

            @SuppressWarnings("unchecked")
            ArgumentCaptor<Collection<UUID>> empleados = ArgumentCaptor.forClass(Collection.class);
            ArgumentCaptor<OffsetDateTime> ahora = ArgumentCaptor.forClass(OffsetDateTime.class);
            verify(turnoRepository).findBloqueantes(eq(negocio.getId()), empleados.capture(), eq(LUNES),
                    ahora.capture());
            assertThat(empleados.getValue()).containsExactly(empleado.getId());
            assertThat(ahora.getValue().toInstant()).isEqualTo(CLOCK.instant());
        }

        @Test
        void turnoDeOtroEmpleadoNoBloqueaAlPrestadorConsultado() {
            stubBase(List.of(empleado, companero));
            stubFranjas(LUNES, franja("09:00", "11:00", 0, null));
            stubTurnos(Fixtures.turno(negocio, companero, servicio, LUNES, "09:00", "10:00", EstadoTurno.CONFIRMADO));

            assertThat(horas(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES)))
                    .containsExactly(LocalTime.of(9, 0), LocalTime.of(10, 0));
        }

        // ---------------- Horarios pasados (Clock.fixed) ----------------

        @Test
        void hoyExcluyeSlotsYaIniciadosYElQueEmpiezaJustoAhora() {
            AgendaService alas10 = conClock(Fixtures.clockEn(LUNES, LocalTime.of(10, 0)));
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, null));
            stubTurnos();

            assertThat(horas(alas10.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES)))
                    .containsExactly(LocalTime.of(11, 0));
        }

        @Test
        void hoyUnMinutoAntesDelInicioElSlotSigueDisponible() {
            AgendaService alas0959 = conClock(Fixtures.clockEn(LUNES, LocalTime.of(9, 59)));
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, null));
            stubTurnos();

            assertThat(horas(alas0959.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES)))
                    .containsExactly(LocalTime.of(10, 0), LocalTime.of(11, 0));
        }

        @Test
        void hoyDespuesDelUltimoSlotDevuelveVacio() {
            AgendaService tarde = conClock(Fixtures.clockEn(LUNES, LocalTime.of(20, 0)));
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, null));
            stubTurnos();

            assertThat(tarde.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES).slots()).isEmpty();
        }

        @Test
        void elDiaDeHoySeEvaluaEnHoraArgentinaYNoEnUtc() {
            // 22:30 del domingo 13/12 en Argentina = 01:30 UTC del lunes: el lunes sigue siendo futuro.
            AgendaService domingoNoche = conClock(Fixtures.clockEn(LUNES.minusDays(1), LocalTime.of(22, 30)));
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("00:00", "03:00", 0, null));
            stubTurnos();

            assertThat(horas(domingoNoche.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES)))
                    .containsExactly(LocalTime.of(0, 0), LocalTime.of(1, 0), LocalTime.of(2, 0));
        }

        // ---------------- Cualquier empleado ----------------

        @Test
        void cualquierEmpleadoCombinaPrestadoresOrdenadosPorHoraYNombre() {
            stubBase(List.of(empleado, companero));
            stubFranjas(LUNES,
                    franja("09:00", "11:00", 0, null),
                    Fixtures.franja(negocio, companero, servicio, DIA_LUNES, "10:00", "12:00", 0, null));
            stubTurnos();

            DisponibilidadResponse r = service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES);

            assertThat(r.slots()).extracting(SlotDisponibleResponse::horaInicio, SlotDisponibleResponse::empleadoNombre)
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple(LocalTime.of(9, 0), "Martin Diaz"),
                            org.assertj.core.groups.Tuple.tuple(LocalTime.of(10, 0), "Ana Ruiz"),
                            org.assertj.core.groups.Tuple.tuple(LocalTime.of(10, 0), "Martin Diaz"),
                            org.assertj.core.groups.Tuple.tuple(LocalTime.of(11, 0), "Ana Ruiz"));
        }

        @Test
        void empleadoIndicadoSoloDevuelveSusSlots() {
            stubBase(List.of(empleado, companero));
            stubFranjas(LUNES, franja("09:00", "10:00", 0, null));
            stubTurnos();

            DisponibilidadResponse r = service.calcularDisponibilidad(negocio.getId(), servicio.getId(),
                    empleado.getId(), LUNES);

            assertThat(r.slots()).singleElement().satisfies(s -> assertThat(s.empleadoId()).isEqualTo(empleado.getId()));
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Collection<UUID>> empleados = ArgumentCaptor.forClass(Collection.class);
            verify(agendaRepository).findAplicables(eq(negocio.getId()), empleados.capture(), eq(servicio.getId()),
                    eq(DIA_LUNES));
            assertThat(empleados.getValue()).containsExactly(empleado.getId());
        }

        @Test
        void franjaGenericaYEspecificaSolapadasNoDuplicanSlots() {
            stubBase(List.of(empleado));
            stubFranjas(LUNES,
                    franja("09:00", "11:00", 0, null),
                    Fixtures.franja(negocio, empleado, null, DIA_LUNES, "09:00", "12:00", 0, null));
            stubTurnos();

            assertThat(horas(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES)))
                    .containsExactly(LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0));
        }

        @Test
        void franjaDeEmpleadoQueNoEsPrestadorActivoSeIgnora() {
            stubBase(List.of(empleado));
            stubFranjas(LUNES, Fixtures.franja(negocio, companero, servicio, DIA_LUNES, "09:00", "12:00", 0, null));
            stubTurnos();

            assertThat(service.calcularDisponibilidad(negocio.getId(), servicio.getId(), null, LUNES).slots())
                    .isEmpty();
        }

        // ---------------- buscarSlotDisponible ----------------

        @Test
        void buscarSlotDisponibleEncuentraElHorarioExacto() {
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, null));
            stubTurnos();

            Optional<SlotDisponibleResponse> slot = service.buscarSlotDisponible(negocio.getId(), servicio.getId(),
                    empleado.getId(), LUNES, LocalTime.of(10, 0));

            assertThat(slot).hasValueSatisfying(s -> assertThat(s.horaFin()).isEqualTo(LocalTime.of(11, 0)));
        }

        @Test
        void buscarSlotDisponibleVacioSiElHorarioNoCoincideConUnSlot() {
            stubBase(List.of(empleado));
            stubFranjas(LUNES, franja("09:00", "12:00", 0, null));
            stubTurnos();

            assertThat(service.buscarSlotDisponible(negocio.getId(), servicio.getId(), empleado.getId(), LUNES,
                    LocalTime.of(10, 30))).isEmpty();
        }

        @Test
        void buscarSlotDisponibleExigeEmpleadoYHora() {
            assertThatThrownBy(() -> service.buscarSlotDisponible(negocio.getId(), servicio.getId(), null, LUNES,
                    LocalTime.of(10, 0))).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> service.buscarSlotDisponible(negocio.getId(), servicio.getId(),
                    empleado.getId(), LUNES, null)).isInstanceOf(NullPointerException.class);
        }
    }

    // ==================================================================
    // Contrato de la consulta findBloqueantes (filtro de estados en JPQL)
    // ==================================================================

    /**
     * El filtro de estados que bloquean la agenda vive en la JPQL de
     * {@link TurnoRepository#findBloqueantes}; con Mockito no se ejecuta, así que se verifica
     * el contrato del texto de la consulta contra docs/02.
     */
    @Nested
    @DisplayName("Contrato JPQL de findBloqueantes (docs/02 §2 y §3)")
    class ContratoBloqueantes {

        private String jpql() throws NoSuchMethodException {
            return TurnoRepository.class
                    .getMethod("findBloqueantes", UUID.class, Collection.class, LocalDate.class, OffsetDateTime.class)
                    .getAnnotation(Query.class).value().replaceAll("\\s+", " ");
        }

        @Test
        void canceladoYReprogramadoNoBloquean() throws Exception {
            assertThat(jpql()).contains("t.estado not in (" + TurnoRepository.ESTADO + "CANCELADO, "
                    + TurnoRepository.ESTADO + "REPROGRAMADO)");
        }

        @Test
        void filtraPorNegocioEmpleadosYFecha() throws Exception {
            assertThat(jpql()).contains("t.negocio.id = :negocioId").contains("t.empleado.id in :empleadoIds")
                    .contains("t.fecha = :fecha");
        }

        @Test
        void pendientePagoSoloBloqueaMientrasElBloqueoNoVencio() throws Exception {
            assertThat(jpql()).contains("t.estado <> " + TurnoRepository.ESTADO + "PENDIENTE_PAGO or t.bloqueoExpiraEn");
        }

        /**
         * docs/02 §2.4: un PENDIENTE_PAGO vence cuando {@code bloqueo_expira_en < now()}. Por lo
         * tanto en el instante exacto {@code bloqueo_expira_en == now} el bloqueo sigue vigente
         * (el scheduler no lo libera y la exclusion constraint de la BD lo sigue contando), y la
         * disponibilidad no debería ofrecer ese slot. La condición vigente es {@code >= :ahora}.
         */
        @Test
        void bordeBloqueoQueVenceEnElMismoInstanteSigueBloqueando() throws Exception {
            assertThat(jpql()).contains("t.bloqueoExpiraEn >= :ahora");
        }
    }
}
