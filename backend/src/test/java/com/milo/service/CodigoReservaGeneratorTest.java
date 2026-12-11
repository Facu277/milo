package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.milo.repository.TurnoRepository;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CodigoReservaGeneratorTest {

    @Mock private TurnoRepository turnoRepository;

    @Test
    void generaCodigoConPrefijoYAlfabetoSinAmbiguedades() {
        CodigoReservaGenerator gen = new CodigoReservaGenerator(turnoRepository, new Random(42));
        when(turnoRepository.existsByCodigoReserva(anyString())).thenReturn(false);

        String codigo = gen.generar();

        assertThat(codigo).matches("TRN-[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}");
        assertThat(codigo).doesNotContain("0", "O", "1", "I", "L");
    }

    @Test
    void esDeterministicoConLaMismaSemilla() {
        String a = new CodigoReservaGenerator(turnoRepository, new Random(7)).candidato();
        String b = new CodigoReservaGenerator(turnoRepository, new Random(7)).candidato();
        assertThat(a).isEqualTo(b);
    }

    @Test
    void reintentaSiElCodigoYaExiste() {
        CodigoReservaGenerator gen = new CodigoReservaGenerator(turnoRepository, new Random(1));
        when(turnoRepository.existsByCodigoReserva(anyString())).thenReturn(true, true, false);

        String codigo = gen.generar();

        assertThat(codigo).startsWith(CodigoReservaGenerator.PREFIJO);
        verify(turnoRepository, times(3)).existsByCodigoReserva(anyString());
    }

    @Test
    void fallaTrasAgotarLosIntentos() {
        CodigoReservaGenerator gen = new CodigoReservaGenerator(turnoRepository, new Random(1));
        when(turnoRepository.existsByCodigoReserva(anyString())).thenReturn(true);

        assertThatThrownBy(gen::generar).isInstanceOf(IllegalStateException.class);
        verify(turnoRepository, times(CodigoReservaGenerator.MAX_INTENTOS)).existsByCodigoReserva(anyString());
    }

    @Test
    void constructorPublicoUsaSecureRandom() {
        when(turnoRepository.existsByCodigoReserva(anyString())).thenReturn(false);
        assertThat(new CodigoReservaGenerator(turnoRepository).generar()).hasSize(10);
    }
}
