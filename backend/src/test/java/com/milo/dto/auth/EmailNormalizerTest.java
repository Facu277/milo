package com.milo.dto.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EmailNormalizerTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Juan@Mail.COM|juan@mail.com",
            "'  juan@mail.com  '|juan@mail.com",
            "'\tOWNER@MILO.COM\t'|owner@milo.com",
            "ya@normalizado.com|ya@normalizado.com"
    })
    void debeRecortarYPasarAMinusculas(String entrada, String esperado) {
        assertThat(EmailNormalizer.normalizar(entrada)).isEqualTo(esperado);
    }

    @Test
    void debeDevolverNullConEntradaNula() {
        assertThat(EmailNormalizer.normalizar(null)).isNull();
    }

    @Test
    void debeUsarLocaleRootAunqueElLocalePorDefectoSeaTurco() {
        Locale anterior = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            // Con Locale turco, "I".toLowerCase() daría "ı" (i sin punto).
            assertThat(EmailNormalizer.normalizar("ADMIN@MILO.COM")).isEqualTo("admin@milo.com");
        } finally {
            Locale.setDefault(anterior);
        }
    }

    @Test
    void loginRequestNormalizaElEmailYNoExponeLaContrasena() {
        LoginRequest req = new LoginRequest("  Owner@Milo.COM ", "secreta123");

        assertThat(req.email()).isEqualTo("owner@milo.com");
        assertThat(req.toString()).doesNotContain("secreta123");
    }

    @Test
    void registroNormalizaElEmailYNoExponeLaContrasena() {
        RegistroClienteRequest req = new RegistroClienteRequest("Juan", " JUAN@Mail.com ", "1155554444",
                null, "secreta123", true);

        assertThat(req.email()).isEqualTo("juan@mail.com");
        assertThat(req.toString()).doesNotContain("secreta123");
    }

    @Test
    void authResponseNoExponeElTokenEnToString() {
        AuthResponse resp = new AuthResponse("jwt.secreto.firma", AuthResponse.TIPO_BEARER, null, 7200, null);

        assertThat(resp.toString()).doesNotContain("jwt.secreto.firma");
    }
}
