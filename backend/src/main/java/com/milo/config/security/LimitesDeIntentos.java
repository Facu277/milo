package com.milo.config.security;

import com.milo.config.LimiteIntentosProperties;
import com.milo.dto.auth.EmailNormalizer;
import com.milo.exception.DemasiadosIntentosException;
import java.time.Clock;
import java.util.OptionalLong;
import org.springframework.stereotype.Component;

/**
 * Los tres limitadores de intentos de la aplicación ({@code milo.seguridad.limite-intentos.*}):
 * <ul>
 *   <li>{@link #porIp()}: POST públicos (login y registros) por IP y endpoint
 *       ({@link LimiteIntentosFilter}, alcance {@code IP}).</li>
 *   <li>{@link #porUsuario()}: operaciones sensibles por usuario autenticado, clave = {@code sub}
 *       del JWT ({@link LimiteIntentosFilter}, alcance {@code USUARIO}).</li>
 *   <li>Logins fallidos por email ({@link #verificarLoginPorEmail} / {@link #registrarLoginFallido}):
 *       frena la fuerza bruta distribuida contra una misma cuenta desde muchas IPs. Se cuenta en
 *       {@code AuthService} al fallar el login (no hace falta leer el body en un filtro).</li>
 * </ul>
 */
@Component
public class LimitesDeIntentos {

    private final LimitadorVentanaFija porIp;
    private final LimitadorVentanaFija porUsuario;
    private final LimitadorVentanaFija loginFallidoPorEmail;

    public LimitesDeIntentos(LimiteIntentosProperties props, Clock clock) {
        this.porIp = new LimitadorVentanaFija("ip-endpoint", props.maximo(), props.ventana(), props.maxClaves(), clock);
        this.porUsuario = new LimitadorVentanaFija("usuario-operacion", props.maximoPorUsuario(), props.ventana(),
                props.maxClaves(), clock);
        this.loginFallidoPorEmail = new LimitadorVentanaFija("login-email", props.maximoFallidosPorEmail(),
                props.ventana(), props.maxClaves(), clock);
    }

    public LimitadorVentanaFija porIp() {
        return porIp;
    }

    public LimitadorVentanaFija porUsuario() {
        return porUsuario;
    }

    /**
     * Antes de verificar la contraseña: si el email ya acumuló el máximo de fallos en la ventana,
     * responde 429 sin mirar la contraseña (ni siquiera la correcta pasa: si no, el 429 dejaría de
     * frenar la adivinación). Se aplica igual a emails inexistentes, así no revela si la cuenta existe.
     *
     * @throws DemasiadosIntentosException (429)
     */
    public void verificarLoginPorEmail(String email) {
        OptionalLong espera = loginFallidoPorEmail.consultar(clave(email));
        if (espera.isPresent()) {
            throw new DemasiadosIntentosException(espera.getAsLong());
        }
    }

    public void registrarLoginFallido(String email) {
        loginFallidoPorEmail.registrar(clave(email));
    }

    public void registrarLoginExitoso(String email) {
        loginFallidoPorEmail.reiniciar(clave(email));
    }

    private static String clave(String email) {
        String normalizado = EmailNormalizer.normalizar(email);
        return normalizado == null ? "" : normalizado;
    }
}
