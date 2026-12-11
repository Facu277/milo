package com.milo.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.milo.domain.enums.MetodoPago;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class FormatoTextoTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "28500       | $ 28.500,00",
            "15000.00    | $ 15.000,00",
            "0           | $ 0,00",
            "999.995     | $ 1.000,00",
            "1234567.5   | $ 1.234.567,50",
            "12.3        | $ 12,30",
            "-500        | -$ 500,00"})
    void montoEnPesosArgentinos(String monto, String esperado) {
        assertThat(FormatoTexto.ars(new BigDecimal(monto))).isEqualTo(esperado);
    }

    @Test
    void montoNuloSeMuestraComoCero() {
        assertThat(FormatoTexto.ars(null)).isEqualTo("$ 0,00");
    }

    @Test
    void fechaLargaEnEspaniol() {
        assertThat(FormatoTexto.fechaLarga(LocalDate.of(2026, 12, 12))).isEqualTo("sábado 12 de diciembre de 2026");
        assertThat(FormatoTexto.fechaLarga(LocalDate.of(2026, 3, 2))).isEqualTo("lunes 2 de marzo de 2026");
    }

    @Test
    void horaConSufijoHs() {
        assertThat(FormatoTexto.hora(LocalTime.of(9, 5))).isEqualTo("09:05 hs");
    }

    @Test
    void medioDePago() {
        assertThat(FormatoTexto.medioDePago(MetodoPago.MERCADO_PAGO)).isEqualTo("Mercado Pago");
        assertThat(FormatoTexto.medioDePago(MetodoPago.TRANSFERENCIA)).isEqualTo("Transferencia bancaria");
        assertThat(FormatoTexto.medioDePago(null)).isEqualTo("Sin informar");
    }

    @Test
    void escapaLosCaracteresHtmlYConservaLosAcentos() {
        assertThat(FormatoTexto.html("<script>alert(\"x\") & 'y'</script>"))
                .isEqualTo("&lt;script&gt;alert(&quot;x&quot;) &amp; &#39;y&#39;&lt;/script&gt;");
        assertThat(FormatoTexto.html("Estética Belgrano")).isEqualTo("Estética Belgrano");
        assertThat(FormatoTexto.html(null)).isEmpty();
    }

    @Test
    void recortaTextosLargos() {
        assertThat(FormatoTexto.recortar("abcdef", 4)).isEqualTo("abc…");
        assertThat(FormatoTexto.recortar("abcd", 4)).isEqualTo("abcd");
        assertThat(FormatoTexto.recortar(null, 4)).isNull();
    }

    @Test
    void textosLimpiarDejaNuloLoVacio() {
        assertThat(Textos.limpiar("  hola ")).isEqualTo("hola");
        assertThat(Textos.limpiar("   ")).isNull();
        assertThat(Textos.limpiar(null)).isNull();
    }
}
