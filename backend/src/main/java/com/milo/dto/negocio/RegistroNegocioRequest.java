package com.milo.dto.negocio;

import com.milo.dto.auth.EmailNormalizer;
import com.milo.dto.comun.Patrones;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Alta pública de un negocio junto con su primer ADMIN (una sola transacción).
 *
 * <p>Ley 25.326 art. 5: {@code aceptoLey25326} es {@link Boolean} para que su ausencia falle
 * con {@code @NotNull} en lugar de interpretarse como {@code false}. La fecha del
 * consentimiento la fija el servidor (Clock), nunca el cliente.
 *
 * @param cantidadEmpleados        opcional; por defecto 1
 * @param duracionDefinidaPorAdmin opcional; por defecto {@code true} (duración fija por servicio)
 * @param cbu                      opcional; 22 dígitos
 */
public record RegistroNegocioRequest(
        @NotBlank(message = "El nombre del negocio es obligatorio.")
        @Size(max = 150, message = "El nombre del negocio no puede superar los 150 caracteres.")
        String nombre,

        @NotBlank(message = "El rubro es obligatorio.")
        @Size(max = 150, message = "El rubro no puede superar los 150 caracteres.")
        String rubro,

        @Size(max = 2000, message = "La descripción no puede superar los 2000 caracteres.")
        String descripcion,

        @NotBlank(message = "La dirección del local es obligatoria (la atención es 100 % presencial).")
        @Size(max = 255, message = "La dirección no puede superar los 255 caracteres.")
        String direccionLocal,

        @Pattern(regexp = Patrones.TELEFONO_OPCIONAL, message = Patrones.MSG_TELEFONO)
        String telefono,

        @Email(message = "El email del negocio no tiene un formato válido.")
        @Size(max = 255, message = "El email del negocio no puede superar los 255 caracteres.")
        String email,

        @Min(value = 1, message = "La cantidad de empleados debe ser al menos 1.")
        @Max(value = 1000, message = "La cantidad de empleados no puede superar 1000.")
        Integer cantidadEmpleados,

        Boolean duracionDefinidaPorAdmin,

        @Pattern(regexp = Patrones.CBU_OPCIONAL, message = Patrones.MSG_CBU)
        String cbu,

        @Size(max = 100, message = "El alias no puede superar los 100 caracteres.")
        String cbuAlias,

        @NotNull(message = "Los datos del administrador son obligatorios.")
        @Valid
        AdminNegocio admin,

        @NotNull(message = "Debés aceptar la Política de Privacidad (Ley 25.326) para registrar el negocio.")
        @AssertTrue(message = "Debés aceptar la Política de Privacidad (Ley 25.326) para registrar el negocio.")
        Boolean aceptoLey25326) {

    public RegistroNegocioRequest {
        email = EmailNormalizer.normalizar(email);
    }

    /**
     * Sin datos de contacto, CBU ni secretos: puede terminar en logs o mensajes de error. Los datos
     * públicos del local (nombre, rubro, dirección) sí se muestran.
     */
    @Override
    public String toString() {
        return "RegistroNegocioRequest[nombre=" + nombre + ", rubro=" + rubro + ", direccionLocal=" + direccionLocal
                + ", telefono=" + (telefono != null ? "***" : null) + ", email=" + (email != null ? "***" : null)
                + ", cantidadEmpleados=" + cantidadEmpleados + ", duracionDefinidaPorAdmin=" + duracionDefinidaPorAdmin
                + ", cbu=" + (cbu != null ? "***" : null) + ", cbuAlias=" + (cbuAlias != null ? "***" : null)
                + ", admin=" + admin + ", aceptoLey25326=" + aceptoLey25326 + "]";
    }

    /** Primer ADMIN del negocio (su email debe ser único entre todas las cuentas de Milo). */
    public record AdminNegocio(
            @NotBlank(message = "El nombre completo del administrador es obligatorio.")
            @Size(max = 150, message = "El nombre completo no puede superar los 150 caracteres.")
            String nombreCompleto,

            @NotBlank(message = "El email del administrador es obligatorio.")
            @Email(message = "El email del administrador no tiene un formato válido.")
            @Size(max = 255, message = "El email no puede superar los 255 caracteres.")
            String email,

            @Pattern(regexp = Patrones.TELEFONO_OPCIONAL, message = Patrones.MSG_TELEFONO)
            String telefono,

            @NotBlank(message = "La contraseña es obligatoria.")
            @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres.")
            String password) {

        public AdminNegocio {
            email = EmailNormalizer.normalizar(email);
        }

        @Override
        public String toString() {
            return "AdminNegocio[nombreCompleto=" + (nombreCompleto != null ? "***" : null)
                    + ", email=" + (email != null ? "***" : null) + ", telefono=" + (telefono != null ? "***" : null)
                    + ", password=***]";
        }
    }
}
