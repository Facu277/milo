package com.milo.config.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import lombok.extern.slf4j.Slf4j;

/**
 * Contador de intentos por clave con ventana fija, en memoria y con tamaño acotado. Lo usan el
 * límite por IP de los endpoints públicos, el de logins fallidos por email y el de operaciones
 * sensibles por usuario autenticado ({@link LimitesDeIntentos}).
 *
 * <h2>Memoria acotada sin barrer el mapa en cada request</h2>
 * Las entradas se guardan en orden de inserción y una clave cuya ventana venció se reinserta al
 * final; como todas las ventanas duran lo mismo, el orden de inserción coincide con el de inicio
 * de ventana y las vencidas forman siempre un <b>prefijo</b> del mapa. Cada operación purga ese
 * prefijo y se detiene en la primera vigente: costo amortizado O(1) (cada entrada se borra una
 * sola vez), nunca un recorrido O(n).
 * <p>Si aun así el mapa llega a {@code maxClaves} (muchas claves distintas dentro de una misma
 * ventana), se descarta la más antigua. <b>Decisión — fail-open por clave:</b> descartar reinicia
 * el contador de esa clave; la alternativa (rechazar claves nuevas con el mapa lleno) permitiría
 * que un atacante con muchas IPs dejara sin login a todos los demás.
 *
 * <p>Thread-safe con un monitor único: las operaciones son O(1) y no hacen I/O. Estado de una sola
 * instancia (MVP); con varias réplicas habría que moverlo a un almacén compartido.
 */
@Slf4j
public final class LimitadorVentanaFija {

    private static final int AVISAR_CADA_DESCARTES = 1_000;

    private final String nombre;
    private final int maximo;
    private final Duration ventana;
    private final int maxClaves;
    private final Clock clock;
    private final LinkedHashMap<String, Ventana> ventanas = new LinkedHashMap<>();
    private long descartadas;

    private static final class Ventana {
        private final Instant inicio;
        private int intentos;

        private Ventana(Instant inicio) {
            this.inicio = inicio;
        }
    }

    /**
     * @param nombre    para los logs (nunca se loguean las claves: pueden ser IPs o emails)
     * @param maximo    intentos permitidos por clave dentro de cada ventana
     * @param ventana   duración de la ventana fija
     * @param maxClaves tope de claves en memoria
     */
    public LimitadorVentanaFija(String nombre, int maximo, Duration ventana, int maxClaves, Clock clock) {
        if (maximo <= 0 || maxClaves <= 0 || ventana == null || ventana.isNegative() || ventana.isZero()) {
            throw new IllegalArgumentException("maximo, ventana y maxClaves deben ser positivos");
        }
        this.nombre = Objects.requireNonNull(nombre, "nombre");
        this.maximo = maximo;
        this.ventana = ventana;
        this.maxClaves = maxClaves;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Registra un intento de {@code clave}.
     *
     * @return vacío si el intento está dentro del máximo; si lo supera, los segundos (≥ 1) que
     *         faltan para que la ventana se reinicie
     */
    public synchronized OptionalLong registrar(String clave) {
        Instant ahora = clock.instant();
        purgarVencidas(ahora);
        Ventana v = ventanas.get(clave);
        if (v == null || vencida(v, ahora)) {
            if (v != null) {
                ventanas.remove(clave);
            }
            hacerLugar();
            v = new Ventana(ahora);
            ventanas.put(clave, v);
        }
        if (v.intentos <= maximo) {
            v.intentos++; // satura en maximo + 1: sin desbordes con tráfico sostenido
        }
        return v.intentos > maximo ? OptionalLong.of(segundosRestantes(v, ahora)) : OptionalLong.empty();
    }

    /**
     * Consulta sin registrar: la clave ya agotó sus {@code maximo} intentos en la ventana vigente.
     *
     * @return vacío si todavía puede intentar; si no, los segundos (≥ 1) hasta el reinicio
     */
    public synchronized OptionalLong consultar(String clave) {
        Instant ahora = clock.instant();
        purgarVencidas(ahora);
        Ventana v = ventanas.get(clave);
        if (v == null || vencida(v, ahora) || v.intentos < maximo) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(segundosRestantes(v, ahora));
    }

    /** Olvida la clave (p. ej. login exitoso tras algunos fallos). */
    public synchronized void reiniciar(String clave) {
        ventanas.remove(clave);
    }

    /** Claves en memoria (tests y diagnóstico). */
    public synchronized int tamanio() {
        return ventanas.size();
    }

    /** Claves descartadas por llegar a {@code maxClaves} desde el arranque. */
    public synchronized long descartadas() {
        return descartadas;
    }

    private void purgarVencidas(Instant ahora) {
        Iterator<Ventana> it = ventanas.values().iterator();
        while (it.hasNext()) {
            if (!vencida(it.next(), ahora)) {
                return;
            }
            it.remove();
        }
    }

    private void hacerLugar() {
        while (ventanas.size() >= maxClaves) {
            Iterator<Map.Entry<String, Ventana>> it = ventanas.entrySet().iterator();
            it.next();
            it.remove();
            if (descartadas++ % AVISAR_CADA_DESCARTES == 0) {
                log.warn("Limitador '{}' lleno ({} claves): se descartan las más antiguas (descartadas={})", nombre,
                        maxClaves, descartadas);
            }
        }
    }

    private boolean vencida(Ventana v, Instant ahora) {
        return !ahora.isBefore(v.inicio.plus(ventana));
    }

    private long segundosRestantes(Ventana v, Instant ahora) {
        Duration resta = Duration.between(ahora, v.inicio.plus(ventana));
        long segundos = resta.toSeconds() + (resta.toNanosPart() > 0 ? 1 : 0);
        return Math.max(1, segundos);
    }
}
