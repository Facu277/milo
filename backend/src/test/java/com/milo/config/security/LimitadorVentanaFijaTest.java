package com.milo.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.milo.config.security.LimiteIntentosFilterTest.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("LimitadorVentanaFija (en memoria, acotado)")
class LimitadorVentanaFijaTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-11T13:00:00Z"));

    private LimitadorVentanaFija limitador(int maximo, int maxClaves) {
        return new LimitadorVentanaFija("test", maximo, Duration.ofSeconds(60), maxClaves, clock);
    }

    @Test
    void registrarPermiteHastaElMaximoYDespuesInformaLaEspera() {
        LimitadorVentanaFija l = limitador(2, 100);

        assertThat(l.registrar("a")).isEmpty();
        assertThat(l.registrar("a")).isEmpty();
        clock.avanzar(Duration.ofMillis(10_500));

        // 49,5 s restantes: se redondea hacia arriba.
        assertThat(l.registrar("a")).hasValue(50);
    }

    @Test
    void laEsperaNuncaEsMenorAUnSegundo() {
        LimitadorVentanaFija l = limitador(1, 100);
        l.registrar("a");
        clock.avanzar(Duration.ofMillis(59_999));

        assertThat(l.registrar("a")).hasValue(1);
    }

    @Test
    void consultarNoRegistraYBloqueaRecienAlAlcanzarElMaximo() {
        LimitadorVentanaFija l = limitador(2, 100);

        assertThat(l.consultar("a")).isEmpty();
        assertThat(l.tamanio()).isZero();
        l.registrar("a");
        assertThat(l.consultar("a")).isEmpty();
        l.registrar("a");

        assertThat(l.consultar("a")).hasValue(60);
    }

    @Test
    void reiniciarOlvidaLaClave() {
        LimitadorVentanaFija l = limitador(1, 100);
        l.registrar("a");
        l.registrar("a");

        l.reiniciar("a");

        assertThat(l.registrar("a")).isEmpty();
    }

    @Test
    void lasVentanasVencidasSePurganSinRecorrerTodoElMapa() {
        LimitadorVentanaFija l = limitador(5, 100);
        l.registrar("viejo-1");
        l.registrar("viejo-2");
        clock.avanzar(Duration.ofSeconds(30));
        l.registrar("nuevo");
        clock.avanzar(Duration.ofSeconds(30));

        // A los 60 s vencen las dos primeras (prefijo del mapa); "nuevo" sigue vigente.
        l.registrar("otro");

        assertThat(l.tamanio()).isEqualTo(2);
    }

    @Test
    void unaClaveQueReiniciaSuVentanaPasaAlFinalDelOrden() {
        LimitadorVentanaFija l = limitador(5, 100);
        l.registrar("a");
        clock.avanzar(Duration.ofSeconds(30));
        l.registrar("b");
        clock.avanzar(Duration.ofSeconds(31)); // "a" venció (61 s), "b" no (31 s)

        l.registrar("a"); // purga "a" (prefijo vencido) y la reinserta al final

        clock.avanzar(Duration.ofSeconds(30)); // "b" venció (61 s), "a" no (30 s)
        l.registrar("c");
        assertThat(l.tamanio()).isEqualTo(2);
        assertThat(l.consultar("a")).isEmpty();
    }

    @Test
    void conElMapaLlenoSeDescartaLaClaveMasAntiguaYNuncaSuperaElTope() {
        LimitadorVentanaFija l = limitador(1, 3);
        l.registrar("a");
        l.registrar("a"); // "a" bloqueada
        l.registrar("b");
        l.registrar("c");

        l.registrar("d");

        assertThat(l.tamanio()).isEqualTo(3);
        assertThat(l.descartadas()).isEqualTo(1);
        // Fail-open por clave: el contador de "a" se perdió.
        assertThat(l.registrar("a")).isEmpty();
        assertThat(l.tamanio()).isEqualTo(3);
    }

    @Test
    void unFloodDeClavesDistintasNoHaceCrecerLaMemoria() {
        LimitadorVentanaFija l = limitador(10, 1_000);
        for (int i = 0; i < 50_000; i++) {
            l.registrar("ip-" + i);
        }

        assertThat(l.tamanio()).isEqualTo(1_000);
        assertThat(l.descartadas()).isEqualTo(49_000);
    }

    @Test
    void elContadorSaturaSinDesbordarConTraficoSostenido() {
        LimitadorVentanaFija l = limitador(1, 10);
        OptionalLong ultimo = OptionalLong.empty();
        for (int i = 0; i < 10_000; i++) {
            ultimo = l.registrar("a");
        }
        assertThat(ultimo).isPresent();
    }

    @Test
    void esSeguroConHilosConcurrentes() throws Exception {
        LimitadorVentanaFija l = limitador(100, 1_000);
        AtomicInteger permitidos = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> tareas = new ArrayList<>();
            for (int i = 0; i < 1_000; i++) {
                tareas.add(pool.submit(() -> {
                    if (l.registrar("misma").isEmpty()) {
                        permitidos.incrementAndGet();
                    }
                }));
            }
            for (Future<?> t : tareas) {
                t.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(permitidos.get()).isEqualTo(100);
    }

    @Test
    void rechazaParametrosNoPositivos() {
        assertThatThrownBy(() -> new LimitadorVentanaFija("x", 0, Duration.ofSeconds(1), 1, clock))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimitadorVentanaFija("x", 1, Duration.ZERO, 1, clock))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimitadorVentanaFija("x", 1, Duration.ofSeconds(1), 0, clock))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
