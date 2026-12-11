package com.milo.service;

import com.milo.repository.TurnoRepository;
import java.security.SecureRandom;
import java.util.random.RandomGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Genera códigos de reserva únicos y legibles: {@code TRN-} + 6 caracteres de un alfabeto
 * sin ambigüedades (sin 0/O, 1/I/L), p. ej. {@code TRN-7K3M9Q}. No colisiona con los códigos
 * del seed ({@code TRN-101}..{@code TRN-105}, 3 dígitos). La unicidad la garantiza
 * {@code uk_turnos_codigo_reserva}; acá se verifica antes para reintentar.
 */
@Slf4j
@Component
public class CodigoReservaGenerator {

    public static final String PREFIJO = "TRN-";
    public static final int LONGITUD = 6;
    static final String ALFABETO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    static final int MAX_INTENTOS = 10;

    private final TurnoRepository turnoRepository;
    private final RandomGenerator random;

    @Autowired
    public CodigoReservaGenerator(TurnoRepository turnoRepository) {
        this(turnoRepository, new SecureRandom());
    }

    CodigoReservaGenerator(TurnoRepository turnoRepository, RandomGenerator random) {
        this.turnoRepository = turnoRepository;
        this.random = random;
    }

    public String generar() {
        for (int intento = 0; intento < MAX_INTENTOS; intento++) {
            String codigo = candidato();
            if (!turnoRepository.existsByCodigoReserva(codigo)) {
                return codigo;
            }
            log.debug("Código de reserva {} ya usado, reintentando", codigo);
        }
        throw new IllegalStateException("No se pudo generar un código de reserva único");
    }

    String candidato() {
        StringBuilder sb = new StringBuilder(PREFIJO);
        for (int i = 0; i < LONGITUD; i++) {
            sb.append(ALFABETO.charAt(random.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }
}
