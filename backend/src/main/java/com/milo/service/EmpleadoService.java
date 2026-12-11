package com.milo.service;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.EmpleadoServicio;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.auth.EmailNormalizer;
import com.milo.dto.empleado.EmpleadoActualizarRequest;
import com.milo.dto.empleado.EmpleadoCrearRequest;
import com.milo.dto.empleado.EmpleadoResponse;
import com.milo.dto.empleado.ServicioAsignadoResponse;
import com.milo.dto.publico.PrestadorPublicoResponse;
import com.milo.exception.EmailYaRegistradoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.AgendaEmpleadoRepository;
import com.milo.repository.EmpleadoServicioRepository;
import com.milo.repository.NegocioRepository;
import com.milo.repository.ServicioRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestión de los usuarios del negocio (ADMIN / EMPLEADO) por su ADMIN y de las
 * habilitaciones empleado ↔ servicio ({@code empleado_servicio}).
 *
 * <p>Multi-tenant: el negocio sale del JWT; empleados y servicios de otro negocio responden
 * 404. Salvaguardas: el ADMIN no puede desactivarse ni quitarse el rol a sí mismo, y el
 * negocio conserva siempre al menos un ADMIN activo.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmpleadoService {

    public static final String CODIGO_ROL_INVALIDO = "ROL_INVALIDO";
    public static final String CODIGO_AUTOGESTION_NO_PERMITIDA = "AUTOGESTION_NO_PERMITIDA";
    public static final String CODIGO_ULTIMO_ADMIN = "ULTIMO_ADMIN_ACTIVO";
    public static final String CODIGO_SERVICIO_INACTIVO = "SERVICIO_INACTIVO";
    public static final String CODIGO_ASIGNACION_NO_ENCONTRADA = "ASIGNACION_NO_ENCONTRADA";

    private final UsuarioNegocioRepository usuarioNegocioRepository;
    private final ServicioRepository servicioRepository;
    private final EmpleadoServicioRepository empleadoServicioRepository;
    private final AgendaEmpleadoRepository agendaEmpleadoRepository;
    private final NegocioRepository negocioRepository;
    private final ServicioService servicioService;
    private final AuthService authService;
    private final PasswordEncoder passwordEncoder;
    private final AuthContext authContext;

    // ------------------------------------------------------------------
    // CRUD de usuarios del negocio
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<EmpleadoResponse> listar() {
        UUID negocioId = authContext.negocioIdActual();
        Map<UUID, List<ServicioAsignadoResponse>> asignaciones = empleadoServicioRepository
                .findConServicioDeNegocio(negocioId).stream()
                .collect(Collectors.groupingBy(es -> es.getId().getEmpleadoId(),
                        Collectors.mapping(EmpleadoService::aAsignado, Collectors.toList())));
        return usuarioNegocioRepository.findByNegocioIdOrderByNombreCompletoAsc(negocioId).stream()
                .map(u -> aResponse(u, asignaciones.getOrDefault(u.getId(), List.of())))
                .toList();
    }

    /** @throws RecursoNoEncontradoException (404) inexistente o de otro negocio */
    @Transactional(readOnly = true)
    public EmpleadoResponse obtener(UUID empleadoId) {
        UUID negocioId = authContext.negocioIdActual();
        return conServicios(negocioId, buscarDelNegocio(negocioId, empleadoId));
    }

    /**
     * @throws SolicitudInvalidaException (400) rol distinto de ADMIN/EMPLEADO
     * @throws EmailYaRegistradoException (409) email usado por cualquier cuenta de Milo
     */
    @Transactional
    public EmpleadoResponse crear(EmpleadoCrearRequest request) {
        validarRol(request.rol());
        Negocio negocio = negocioRepository.findById(authContext.negocioIdActual())
                .orElseThrow(() -> new RecursoNoEncontradoException("Negocio no encontrado."));
        String email = EmailNormalizer.normalizar(request.email());
        if (authService.emailRegistrado(email)) {
            throw new EmailYaRegistradoException();
        }

        UsuarioNegocio usuario = new UsuarioNegocio();
        usuario.setNegocio(negocio);
        usuario.setNombreCompleto(request.nombreCompleto().trim());
        usuario.setEmail(email);
        usuario.setTelefono(Textos.limpiar(request.telefono()));
        usuario.setPasswordHash(passwordEncoder.encode(request.password()));
        usuario.setRol(request.rol());
        usuario.setEspecializacion(Textos.limpiar(request.especializacion()));
        usuario.setActivo(true);
        try {
            usuario = usuarioNegocioRepository.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException ex) {
            throw new EmailYaRegistradoException();
        }
        log.info("Usuario de negocio creado id={} rol={} negocio={}", usuario.getId(), usuario.getRol(),
                negocio.getId());
        return aResponse(usuario, List.of());
    }

    /**
     * @throws RecursoNoEncontradoException (404) inexistente o de otro negocio
     * @throws SolicitudInvalidaException   (400) rol inválido
     * @throws ReglaNegocioException        (422) quitarse el rol ADMIN a sí mismo o dejar el
     *                                      negocio sin ADMIN activo
     */
    @Transactional
    public EmpleadoResponse actualizar(UUID empleadoId, EmpleadoActualizarRequest request) {
        validarRol(request.rol());
        UUID negocioId = authContext.negocioIdActual();
        UsuarioNegocio usuario = buscarDelNegocio(negocioId, empleadoId);
        boolean pierdeRolAdmin = usuario.getRol() == RolSistema.ADMIN && request.rol() != RolSistema.ADMIN;
        if (pierdeRolAdmin) {
            if (esUsuarioActual(usuario)) {
                throw new ReglaNegocioException(CODIGO_AUTOGESTION_NO_PERMITIDA,
                        "No podés quitarte a vos mismo el rol de administrador.");
            }
            validarQuedaOtroAdmin(negocioId, usuario);
        }
        usuario.setNombreCompleto(request.nombreCompleto().trim());
        usuario.setTelefono(Textos.limpiar(request.telefono()));
        usuario.setRol(request.rol());
        usuario.setEspecializacion(Textos.limpiar(request.especializacion()));
        return conServicios(negocioId, usuarioNegocioRepository.save(usuario));
    }

    /**
     * Activa o desactiva (baja lógica) un usuario del negocio. Un usuario inactivo no puede
     * iniciar sesión, pierde la sesión vigente y deja de ofrecer disponibilidad.
     *
     * @throws ReglaNegocioException (422) desactivarse a sí mismo o al último ADMIN activo
     */
    @Transactional
    public EmpleadoResponse cambiarActivo(UUID empleadoId, boolean activo) {
        UUID negocioId = authContext.negocioIdActual();
        UsuarioNegocio usuario = buscarDelNegocio(negocioId, empleadoId);
        if (!activo) {
            if (esUsuarioActual(usuario)) {
                throw new ReglaNegocioException(CODIGO_AUTOGESTION_NO_PERMITIDA,
                        "No podés desactivar tu propia cuenta.");
            }
            if (usuario.getRol() == RolSistema.ADMIN && usuario.isActivo()) {
                validarQuedaOtroAdmin(negocioId, usuario);
            }
        }
        usuario.setActivo(activo);
        log.info("Usuario de negocio id={} negocio={} activo={}", usuario.getId(), negocioId, activo);
        return conServicios(negocioId, usuarioNegocioRepository.save(usuario));
    }

    // ------------------------------------------------------------------
    // Asignación empleado ↔ servicio
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<ServicioAsignadoResponse> listarServicios(UUID empleadoId) {
        UUID negocioId = authContext.negocioIdActual();
        buscarDelNegocio(negocioId, empleadoId);
        return serviciosAsignados(negocioId, empleadoId);
    }

    /**
     * Habilita al empleado para prestar el servicio. Idempotente.
     *
     * @throws RecursoNoEncontradoException (404) empleado o servicio inexistente / de otro negocio
     * @throws ReglaNegocioException        (422) servicio dado de baja
     */
    @Transactional
    public List<ServicioAsignadoResponse> asignarServicio(UUID empleadoId, UUID servicioId) {
        UUID negocioId = authContext.negocioIdActual();
        UsuarioNegocio empleado = buscarDelNegocio(negocioId, empleadoId);
        Servicio servicio = buscarServicioDelNegocio(negocioId, servicioId);
        if (!servicio.isActivo()) {
            throw new ReglaNegocioException(CODIGO_SERVICIO_INACTIVO,
                    "No se puede asignar un servicio dado de baja.");
        }
        if (!empleadoServicioRepository.existeHabilitacion(negocioId, empleadoId, servicioId)) {
            empleadoServicioRepository.save(new EmpleadoServicio(empleado, servicio, empleado.getNegocio()));
            log.info("Servicio {} asignado a empleado {} (negocio {})", servicioId, empleadoId, negocioId);
        }
        return serviciosAsignados(negocioId, empleadoId);
    }

    /**
     * Quita la habilitación y elimina las franjas de agenda atadas a ese par (dejarían de ser
     * reservables). Los turnos ya tomados no se modifican.
     *
     * @throws RecursoNoEncontradoException (404) empleado, servicio o asignación inexistente
     */
    @Transactional
    public List<ServicioAsignadoResponse> quitarServicio(UUID empleadoId, UUID servicioId) {
        UUID negocioId = authContext.negocioIdActual();
        buscarDelNegocio(negocioId, empleadoId);
        buscarServicioDelNegocio(negocioId, servicioId);
        EmpleadoServicio asignacion = empleadoServicioRepository
                .buscarHabilitacion(negocioId, empleadoId, servicioId)
                .orElseThrow(() -> new RecursoNoEncontradoException(CODIGO_ASIGNACION_NO_ENCONTRADA,
                        "El empleado no tiene asignado ese servicio."));
        empleadoServicioRepository.delete(asignacion);
        // Bulk delete: flushea antes el delete de la asignación y limpia el contexto después.
        int franjas = agendaEmpleadoRepository.eliminarDeEmpleadoYServicio(negocioId, empleadoId, servicioId);
        log.info("Servicio {} quitado a empleado {} (negocio {}); franjas eliminadas={}",
                servicioId, empleadoId, negocioId, franjas);
        return serviciosAsignados(negocioId, empleadoId);
    }

    // ------------------------------------------------------------------
    // Portal público
    // ------------------------------------------------------------------

    /**
     * Prestadores activos de un servicio activo de un negocio HABILITADO (sin email ni teléfono).
     *
     * @throws RecursoNoEncontradoException (404) negocio no visible o servicio inexistente/inactivo
     */
    @Transactional(readOnly = true)
    public List<PrestadorPublicoResponse> listarPrestadoresPublicos(UUID negocioId, UUID servicioId) {
        Servicio servicio = servicioService.buscarActivoPublico(negocioId, servicioId);
        return usuarioNegocioRepository.findPrestadoresActivos(negocioId, servicio.getId()).stream()
                .map(u -> new PrestadorPublicoResponse(u.getId(), u.getNombreCompleto(), u.getEspecializacion()))
                .toList();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Usuario del negocio indicado; 404 si no existe o es de otro negocio. Lo reutiliza
     * AgendaService para validar el empleado contra el tenant del token.
     */
    UsuarioNegocio buscarDelNegocio(UUID negocioId, UUID empleadoId) {
        return usuarioNegocioRepository.findByIdAndNegocioId(empleadoId, negocioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado."));
    }

    private Servicio buscarServicioDelNegocio(UUID negocioId, UUID servicioId) {
        return servicioRepository.findByIdAndNegocioId(servicioId, negocioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Servicio no encontrado."));
    }

    private List<ServicioAsignadoResponse> serviciosAsignados(UUID negocioId, UUID empleadoId) {
        return empleadoServicioRepository.findConServicioDeEmpleado(negocioId, empleadoId).stream()
                .map(EmpleadoService::aAsignado)
                .toList();
    }

    private EmpleadoResponse conServicios(UUID negocioId, UsuarioNegocio usuario) {
        return aResponse(usuario, serviciosAsignados(negocioId, usuario.getId()));
    }

    private boolean esUsuarioActual(UsuarioNegocio usuario) {
        return usuario.getId().equals(authContext.usuarioActual().id());
    }

    private void validarQuedaOtroAdmin(UUID negocioId, UsuarioNegocio usuario) {
        long adminsActivos = usuarioNegocioRepository.countByNegocioIdAndRolAndActivoTrue(negocioId, RolSistema.ADMIN);
        long restantes = usuario.isActivo() ? adminsActivos - 1 : adminsActivos;
        if (restantes < 1) {
            throw new ReglaNegocioException(CODIGO_ULTIMO_ADMIN,
                    "El negocio debe conservar al menos un administrador activo.");
        }
    }

    private static void validarRol(RolSistema rol) {
        if (rol != RolSistema.ADMIN && rol != RolSistema.EMPLEADO) {
            throw new SolicitudInvalidaException(CODIGO_ROL_INVALIDO,
                    "El rol de un usuario del negocio debe ser ADMIN o EMPLEADO.");
        }
    }

    private static ServicioAsignadoResponse aAsignado(EmpleadoServicio es) {
        Servicio s = es.getServicio();
        return new ServicioAsignadoResponse(s.getId(), s.getNombre(), s.getDuracionMinutos(), s.isActivo());
    }

    private static EmpleadoResponse aResponse(UsuarioNegocio u, List<ServicioAsignadoResponse> servicios) {
        return new EmpleadoResponse(u.getId(), u.getNombreCompleto(), u.getEmail(), u.getTelefono(), u.getRol(),
                u.getEspecializacion(), u.isActivo(), servicios);
    }
}
