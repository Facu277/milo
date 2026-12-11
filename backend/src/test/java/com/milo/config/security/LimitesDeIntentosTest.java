package com.milo.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.milo.config.LimiteIntentosProperties;
import com.milo.config.security.LimiteIntentosFilterTest.MutableClock;
import com.milo.exception.DemasiadosIntentosException;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("LimitesDeIntentos: logins fallidos por email")
class LimitesDeIntentosTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-11T13:00:00Z"));
    private LimitesDeIntentos limites;

    @BeforeEach
    void setUp() {
        limites = new LimitesDeIntentos(new LimiteIntentosProperties(10, 60, 3, 10, 1_000), clock);
    }

    @Test
    void conElMaximoDeFallosElEmailQuedaBloqueadoHastaQueVenceLaVentana() {
        for (int i = 0; i < 3; i++) {
            assertThatCode(() -> limites.verificarLoginPorEmail("ana@x.test")).doesNotThrowAnyException();
            limites.registrarLoginFallido("ana@x.test");
        }
        clock.avanzar(Duration.ofSeconds(15));

        assertThatThrownBy(() -> limites.verificarLoginPorEmail("ana@x.test"))
                .isInstanceOf(DemasiadosIntentosException.class)
                .satisfies(e -> assertThat(((DemasiadosIntentosException) e).getReintentarEnSegundos()).isEqualTo(45));

        clock.avanzar(Duration.ofSeconds(45));
        assertThatCode(() -> limites.verificarLoginPorEmail("ana@x.test")).doesNotThrowAnyException();
    }

    @Test
    void laClaveEsElEmailNormalizado() {
        for (int i = 0; i < 3; i++) {
            limites.registrarLoginFallido("  Ana@X.Test ");
        }

        assertThatThrownBy(() -> limites.verificarLoginPorEmail("ana@x.test"))
                .isInstanceOf(DemasiadosIntentosException.class);
        assertThatCode(() -> limites.verificarLoginPorEmail("otra@x.test")).doesNotThrowAnyException();
    }

    @Test
    void unLoginExitosoReiniciaLosFallos() {
        limites.registrarLoginFallido("ana@x.test");
        limites.registrarLoginFallido("ana@x.test");

        limites.registrarLoginExitoso("ana@x.test");
        limites.registrarLoginFallido("ana@x.test");
        limites.registrarLoginFallido("ana@x.test");

        assertThatCode(() -> limites.verificarLoginPorEmail("ana@x.test")).doesNotThrowAnyException();
    }

    @Test
    void cadaLimitadorEsIndependiente() {
        assertThat(limites.porIp()).isNotSameAs(limites.porUsuario());
        for (int i = 0; i < 3; i++) {
            limites.registrarLoginFallido("ana@x.test");
        }
        assertThat(limites.porIp().tamanio()).isZero();
        assertThat(limites.porUsuario().tamanio()).isZero();
    }

    @Test
    void emailNuloNoRompe() {
        assertThatCode(() -> {
            limites.registrarLoginFallido(null);
            limites.verificarLoginPorEmail(null);
        }).doesNotThrowAnyException();
    }
}
