package com.milo.service;

import com.milo.config.security.JwtService;
import com.milo.config.security.LimitesDeIntentos;
import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Owner;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.RolSistema;
import com.milo.dto.auth.AuthResponse;
import com.milo.dto.auth.EmailNormalizer;
import com.milo.dto.auth.LoginRequest;
import com.milo.dto.auth.RegistroClienteRequest;
import com.milo.dto.auth.UsuarioResponse;
import com.milo.exception.ConsentimientoRequeridoException;
import com.milo.exception.CredencialesInvalidasException;
import com.milo.exception.CuentaInactivaException;
import com.milo.exception.DemasiadosIntentosException;
import com.milo.exception.EmailYaRegistradoException;
import com.milo.exception.NegocioDeshabilitadoException;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.TokenInvalidoException;
import com.milo.repository.ClienteRepository;
import com.milo.repository.OwnerRepository;
import com.milo.repository.UsuarioNegocioRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Autenticación (login único para los cuatro roles), registro de clientes y validación de
 * vigencia de la sesión en cada request.
 *
 * <p>Orden de búsqueda en el login: {@code owners} → {@code usuarios_negocio} →
 * {@code clientes} (no anonimizados). El email se normaliza a minúsculas y es único entre
 * las tres tablas (se controla en el registro).
 */
@Slf4j
@Service
public class AuthService {

    private final OwnerRepository ownerRepository;
    private final UsuarioNegocioRepository usuarioNegocioRepository;
    private final ClienteRepository clienteRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LimitesDeIntentos limitesDeIntentos;
    private final Clock clock;

    /**
     * Hash BCrypt de un valor aleatorio (perezoso). Cuando el email no existe se compara igual
     * contra él, para que el tiempo de respuesta no revele si la cuenta existe.
     */
    private volatile String hashFicticio;

    public AuthService(OwnerRepository ownerRepository,
            UsuarioNegocioRepository usuarioNegocioRepository,
            ClienteRepository clienteRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            LimitesDeIntentos limitesDeIntentos,
            Clock clock) {
        this.ownerRepository = ownerRepository;
        this.usuarioNegocioRepository = usuarioNegocioRepository;
        this.clienteRepository = clienteRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.limitesDeIntentos = limitesDeIntentos;
        this.clock = clock;
    }

    // ------------------------------------------------------------------
    // Login
    // ------------------------------------------------------------------

    /**
     * Además del límite por IP (filtro), cuenta los logins fallidos por email: con
     * {@code maximo-fallidos-por-email} fallos en la ventana, ese email responde 429 sin evaluar
     * la contraseña (vale también para emails inexistentes: no revela si la cuenta existe). Un
     * login exitoso reinicia el contador.
     *
     * @throws DemasiadosIntentosException    (429) demasiados logins fallidos para ese email
     * @throws CredencialesInvalidasException (401) email inexistente o contraseña incorrecta (mensaje genérico)
     * @throws NegocioDeshabilitadoException  (403) ADMIN/EMPLEADO de un negocio DESHABILITADO
     * @throws CuentaInactivaException        (403) ADMIN/EMPLEADO dado de baja
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizarEmail(request.email());
        limitesDeIntentos.verificarLoginPorEmail(email);
        try {
            AuthResponse respuesta = autenticar(email, request.password());
            limitesDeIntentos.registrarLoginExitoso(email);
            return respuesta;
        } catch (CredencialesInvalidasException ex) {
            limitesDeIntentos.registrarLoginFallido(email);
            throw ex;
        }
    }

    private AuthResponse autenticar(String email, String password) {
        Optional<Owner> owner = ownerRepository.findByEmailNormalizado(email);
        if (owner.isPresent()) {
            Owner o = owner.get();
            verificarPassword(password, o.getPasswordHash());
            return emitir(new UsuarioAutenticado(o.getId(), o.getEmail(), RolSistema.OWNER, null),
                    o.getNombre(), null);
        }

        Optional<UsuarioNegocio> usuarioNegocio = usuarioNegocioRepository.findByEmailNormalizado(email);
        if (usuarioNegocio.isPresent()) {
            UsuarioNegocio u = usuarioNegocio.get();
            verificarPassword(password, u.getPasswordHash());
            // Recién con la contraseña correcta se revela el estado de la cuenta / negocio.
            validarUsuarioNegocioOperativo(u);
            Negocio negocio = u.getNegocio();
            return emitir(new UsuarioAutenticado(u.getId(), u.getEmail(), u.getRol(), negocio.getId()),
                    u.getNombreCompleto(), negocio.getNombre());
        }

        Optional<Cliente> cliente = clienteRepository.findByEmailNormalizadoAndAnonimizadoFalse(email);
        if (cliente.isPresent()) {
            Cliente c = cliente.get();
            verificarPassword(password, c.getPasswordHash());
            return emitir(new UsuarioAutenticado(c.getId(), c.getEmail(), RolSistema.CLIENTE, null),
                    c.getNombreCompleto(), null);
        }

        igualarTiempoDeRespuesta(password);
        throw new CredencialesInvalidasException();
    }

    // ------------------------------------------------------------------
    // Registro de cliente (Ley 25.326 art. 5)
    // ------------------------------------------------------------------

    /**
     * @throws ConsentimientoRequeridoException (400) sin {@code aceptoLey25326 = true}
     * @throws EmailYaRegistradoException       (409) email ya usado por cualquier cuenta
     */
    @Transactional
    public AuthResponse registrarCliente(RegistroClienteRequest request) {
        if (!Boolean.TRUE.equals(request.aceptoLey25326())) {
            throw new ConsentimientoRequeridoException();
        }
        String email = normalizarEmail(request.email());
        if (emailRegistrado(email)) {
            throw new EmailYaRegistradoException();
        }

        Cliente cliente = new Cliente();
        cliente.setNombreCompleto(request.nombreCompleto().trim());
        cliente.setEmail(email);
        cliente.setTelefono(request.telefono().trim());
        cliente.setDni(request.dni() == null || request.dni().isBlank() ? null : request.dni().trim());
        cliente.setPasswordHash(passwordEncoder.encode(request.password()));
        cliente.setAceptoLey25326(true);
        cliente.setFechaConsentimiento(OffsetDateTime.now(clock));
        cliente.setAnonimizado(false);

        Cliente guardado;
        try {
            guardado = clienteRepository.saveAndFlush(cliente);
        } catch (DataIntegrityViolationException ex) {
            // Carrera entre el exists y el insert: uk_clientes_email_lower (V4).
            throw new EmailYaRegistradoException();
        }
        log.info("Cliente registrado id={}", guardado.getId());

        return emitir(new UsuarioAutenticado(guardado.getId(), guardado.getEmail(), RolSistema.CLIENTE, null),
                guardado.getNombreCompleto(), null);
    }

    // ------------------------------------------------------------------
    // Perfil y vigencia de sesión
    // ------------------------------------------------------------------

    /** Datos del usuario autenticado ({@code GET /api/v1/auth/me}). */
    @Transactional(readOnly = true)
    public UsuarioResponse obtenerPerfil(UsuarioAutenticado usuario) {
        return switch (usuario.rol()) {
            case OWNER -> ownerRepository.findById(usuario.id())
                    .map(o -> new UsuarioResponse(o.getId(), o.getNombre(), o.getEmail(), RolSistema.OWNER, null, null))
                    .orElseThrow(AuthService::usuarioNoEncontrado);
            case ADMIN, EMPLEADO -> usuarioNegocioRepository
                    .findConNegocioByIdAndNegocioId(usuario.id(), usuario.negocioId())
                    .map(u -> new UsuarioResponse(u.getId(), u.getNombreCompleto(), u.getEmail(), u.getRol(),
                            u.getNegocio().getId(), u.getNegocio().getNombre()))
                    .orElseThrow(AuthService::usuarioNoEncontrado);
            case CLIENTE -> clienteRepository.findByIdAndAnonimizadoFalse(usuario.id())
                    .map(c -> new UsuarioResponse(c.getId(), c.getNombreCompleto(), c.getEmail(), RolSistema.CLIENTE,
                            null, null))
                    .orElseThrow(AuthService::usuarioNoEncontrado);
        };
    }

    /**
     * Verifica en cada request que la cuenta del token siga vigente: el JWT es stateless,
     * así que sin esto un ADMIN/EMPLEADO seguiría operando hasta que expire su token aunque
     * el Owner deshabilite el negocio.
     *
     * @throws TokenInvalidoException        (401) la cuenta ya no existe, fue anonimizada, cambió de rol
     *                                       o (CLIENTE) cambió su email por rectificación ARCO
     * @throws NegocioDeshabilitadoException (403) el negocio fue deshabilitado
     * @throws CuentaInactivaException       (403) el usuario del negocio fue dado de baja
     */
    @Transactional(readOnly = true)
    public void verificarSesionVigente(UsuarioAutenticado usuario) {
        switch (usuario.rol()) {
            case OWNER -> {
                if (!ownerRepository.existsById(usuario.id())) {
                    throw TokenInvalidoException.sesionNoVigente();
                }
            }
            case ADMIN, EMPLEADO -> {
                UsuarioNegocio u = usuarioNegocioRepository
                        .findConNegocioByIdAndNegocioId(usuario.id(), usuario.negocioId())
                        .orElseThrow(TokenInvalidoException::sesionNoVigente);
                if (u.getRol() != usuario.rol()) {
                    throw TokenInvalidoException.sesionNoVigente();
                }
                validarUsuarioNegocioOperativo(u);
            }
            case CLIENTE -> {
                // Además de existir y no estar anonimizado, el email del token debe ser el actual:
                // la rectificación ARCO del email invalida los tokens emitidos con el anterior
                // (el email del token resuelve, por ejemplo, la bandeja de emails del cliente).
                if (!clienteRepository.existsVigenteByIdAndEmail(usuario.id(), normalizarEmail(usuario.email()))) {
                    throw TokenInvalidoException.sesionNoVigente();
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** Email en minúsculas y sin espacios en los extremos. */
    public static String normalizarEmail(String email) {
        return EmailNormalizer.normalizar(email);
    }

    /**
     * {@code true} si el email (ya normalizado) pertenece a cualquier cuenta: owners,
     * usuarios_negocio o clientes (incluye anonimizados, cuyo email reemplazado sigue
     * ocupando su lugar). Lo reutilizan el registro de negocio y el alta de empleados.
     */
    @Transactional(readOnly = true)
    public boolean emailRegistrado(String email) {
        return ownerRepository.existsByEmailNormalizado(email)
                || usuarioNegocioRepository.existsByEmailNormalizado(email)
                || clienteRepository.existsByEmailNormalizado(email);
    }

    /**
     * Emite el token de un ADMIN/EMPLEADO recién creado (registro público de negocio).
     * No revalida contraseña: el llamador acaba de crear la cuenta en la misma transacción.
     */
    public AuthResponse emitirTokenUsuarioNegocio(UsuarioNegocio usuario) {
        Negocio negocio = usuario.getNegocio();
        return emitir(new UsuarioAutenticado(usuario.getId(), usuario.getEmail(), usuario.getRol(), negocio.getId()),
                usuario.getNombreCompleto(), negocio.getNombre());
    }

    /**
     * Emite un token nuevo para un cliente (rectificación ARCO del email: el JWT lleva el email
     * y el anterior deja de ser vigente). No revalida contraseña: el llamador ya está autenticado.
     */
    public AuthResponse emitirTokenCliente(Cliente cliente) {
        return emitir(new UsuarioAutenticado(cliente.getId(), cliente.getEmail(), RolSistema.CLIENTE, null),
                cliente.getNombreCompleto(), null);
    }

    private void igualarTiempoDeRespuesta(String password) {
        String hash = hashFicticio;
        if (hash == null) {
            hash = passwordEncoder.encode(UUID.randomUUID().toString());
            hashFicticio = hash;
        }
        if (password != null && hash != null) {
            passwordEncoder.matches(password, hash);
        }
    }

    private void verificarPassword(String password, String hash) {
        if (password == null || hash == null || !passwordEncoder.matches(password, hash)) {
            throw new CredencialesInvalidasException();
        }
    }

    private static void validarUsuarioNegocioOperativo(UsuarioNegocio usuario) {
        Negocio negocio = usuario.getNegocio();
        if (negocio.getEstado() == EstadoNegocio.DESHABILITADO) {
            throw new NegocioDeshabilitadoException(negocio.getNombre());
        }
        if (!usuario.isActivo()) {
            throw new CuentaInactivaException();
        }
    }

    private AuthResponse emitir(UsuarioAutenticado usuario, String nombre, String negocioNombre) {
        JwtService.TokenEmitido emitido = jwtService.generarToken(usuario);
        UsuarioResponse datos = new UsuarioResponse(usuario.id(), nombre, usuario.email(), usuario.rol(),
                usuario.negocioId(), negocioNombre);
        return new AuthResponse(emitido.token(), AuthResponse.TIPO_BEARER, emitido.expiraEn(),
                jwtService.getExpiracionSegundos(), datos);
    }

    private static RecursoNoEncontradoException usuarioNoEncontrado() {
        return new RecursoNoEncontradoException("Usuario no encontrado.");
    }
}
