package com.milo.controller;

import com.milo.dto.negocio.ActualizarNegocioRequest;
import com.milo.dto.negocio.NegocioConfiguracionResponse;
import com.milo.service.NegocioService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Configuración del negocio del ADMIN autenticado (el negocio sale del JWT). */
@RestController
@RequestMapping("/api/v1/admin/negocio")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminNegocioController {

    private final NegocioService negocioService;

    @GetMapping
    public NegocioConfiguracionResponse obtener() {
        return negocioService.obtenerConfiguracion();
    }

    @PutMapping
    public NegocioConfiguracionResponse actualizar(@Valid @RequestBody ActualizarNegocioRequest request) {
        return negocioService.actualizarConfiguracion(request);
    }
}
