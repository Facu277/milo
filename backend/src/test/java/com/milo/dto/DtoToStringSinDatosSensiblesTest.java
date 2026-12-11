package com.milo.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.milo.domain.enums.RolSistema;
import com.milo.dto.auth.LoginRequest;
import com.milo.dto.auth.RegistroClienteRequest;
import com.milo.dto.empleado.EmpleadoCrearRequest;
import com.milo.dto.negocio.RegistroNegocioRequest;
import com.milo.dto.privacidad.RectificacionDatosRequest;
import com.milo.dto.privacidad.SupresionDatosRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * N6: los requests con credenciales o datos personales pueden terminar en logs o mensajes de
 * error vía {@code toString()}: nunca deben mostrar email, teléfono, DNI, CBU ni contraseñas.
 */
@DisplayName("toString() de los DTO sin datos personales ni contraseñas")
class DtoToStringSinDatosSensiblesTest {

    private static final String EMAIL = "ana.gomez@correo.test";
    private static final String PASSWORD = "S3creta!Milo";
    private static final String TELEFONO = "+54 9 11 5555-1234";

    @Test
    void loginRequest() {
        assertThat(new LoginRequest(EMAIL, PASSWORD).toString())
                .doesNotContain(EMAIL).doesNotContain("ana.gomez").doesNotContain(PASSWORD)
                .contains("email=***").contains("password=***");
    }

    @Test
    void registroClienteRequest() {
        String texto = new RegistroClienteRequest("Ana Gómez", EMAIL, TELEFONO, "30111222", PASSWORD, true).toString();

        assertThat(texto).doesNotContain(EMAIL).doesNotContain(PASSWORD).doesNotContain(TELEFONO)
                .doesNotContain("30111222").doesNotContain("Gómez").contains("aceptoLey25326=true");
    }

    @Test
    void empleadoCrearRequest() {
        String texto = new EmpleadoCrearRequest("Ana Gómez", EMAIL, TELEFONO, PASSWORD, RolSistema.EMPLEADO,
                "Cosmetóloga").toString();

        assertThat(texto).doesNotContain(EMAIL).doesNotContain(PASSWORD).doesNotContain(TELEFONO)
                .doesNotContain("Gómez").contains("rol=EMPLEADO");
    }

    @Test
    void registroNegocioRequestYSuAdmin() {
        String cbu = "0170099220000067797370";
        RegistroNegocioRequest request = new RegistroNegocioRequest("Estética Sur", "Estética", null,
                "Av. Siempre Viva 742", TELEFONO, "contacto@esteticasur.test", 2, true, cbu, "estetica.sur.mp",
                new RegistroNegocioRequest.AdminNegocio("Ana Gómez", EMAIL, "+54 11 4444-0000", PASSWORD), true);

        assertThat(request.toString()).doesNotContain(EMAIL).doesNotContain("contacto@esteticasur.test")
                .doesNotContain(PASSWORD).doesNotContain(cbu).doesNotContain("estetica.sur.mp")
                .doesNotContain(TELEFONO).doesNotContain("4444-0000").doesNotContain("Gómez")
                .contains("Estética Sur").contains("aceptoLey25326=true");
    }

    @Test
    void privacidadRequests() {
        assertThat(new RectificacionDatosRequest("Ana Gómez", TELEFONO, EMAIL, "30111222", PASSWORD).toString())
                .doesNotContain(EMAIL).doesNotContain(PASSWORD).doesNotContain(TELEFONO).doesNotContain("30111222")
                .doesNotContain("Gómez");
        assertThat(new SupresionDatosRequest(true, PASSWORD).toString()).doesNotContain(PASSWORD);
    }

    @Test
    void camposAusentesSeMuestranComoNull() {
        assertThat(new LoginRequest(null, null).toString()).contains("email=null");
        assertThat(new SupresionDatosRequest(true, null).toString()).contains("passwordActual=null");
    }
}
