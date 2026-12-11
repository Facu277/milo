package com.milo.service;

import com.milo.domain.enums.MetodoPago;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.web.util.HtmlUtils;

/**
 * Formatos de presentación (emails y textos): ARS {@code $ 15.000,00}, fechas en español de
 * Argentina y escape HTML de datos dinámicos. Los montos se procesan siempre como
 * {@link BigDecimal}; el formato es solo para mostrar.
 */
public final class FormatoTexto {

    public static final Locale LOCALE_AR = Locale.of("es", "AR");

    private static final DateTimeFormatter FECHA_LARGA =
            DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", LOCALE_AR);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private FormatoTexto() {
    }

    /** {@code 15000} → {@code "$ 15.000,00"} (punto de miles, coma decimal, 2 decimales). */
    public static String ars(BigDecimal monto) {
        BigDecimal valor = (monto == null ? BigDecimal.ZERO : monto).setScale(2, RoundingMode.HALF_UP);
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(LOCALE_AR);
        simbolos.setGroupingSeparator('.');
        simbolos.setDecimalSeparator(',');
        DecimalFormat formato = new DecimalFormat("#,##0.00", simbolos);
        String texto = formato.format(valor.abs());
        return (valor.signum() < 0 ? "-$ " : "$ ") + texto;
    }

    /** {@code 2026-12-12} → {@code "sábado 12 de diciembre de 2026"}. */
    public static String fechaLarga(LocalDate fecha) {
        return fecha.format(FECHA_LARGA);
    }

    /** {@code 10:00} → {@code "10:00 hs"}. */
    public static String hora(LocalTime hora) {
        return hora.format(HORA) + " hs";
    }

    public static String medioDePago(MetodoPago metodo) {
        if (metodo == null) {
            return "Sin informar";
        }
        return switch (metodo) {
            case MERCADO_PAGO -> "Mercado Pago";
            case TRANSFERENCIA -> "Transferencia bancaria";
        };
    }

    /** Escapa {@code & < > " '} de datos dinámicos antes de insertarlos en HTML. */
    public static String html(String valor) {
        return valor == null ? "" : HtmlUtils.htmlEscape(valor, "UTF-8");
    }

    /** Recorta un texto plano (p. ej. asunto) a la longitud de la columna. */
    public static String recortar(String valor, int maximo) {
        if (valor == null || valor.length() <= maximo) {
            return valor;
        }
        return valor.substring(0, maximo - 1) + "…";
    }
}
