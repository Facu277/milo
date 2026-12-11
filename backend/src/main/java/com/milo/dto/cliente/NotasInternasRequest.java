package com.milo.dto.cliente;

import jakarta.validation.constraints.Size;

/** Notas internas del negocio sobre un cliente de su cartera ({@code null} o vacío las borra). */
public record NotasInternasRequest(
        @Size(max = 4000, message = "Las notas internas no pueden superar los 4000 caracteres.")
        String notasInternas) {
}
