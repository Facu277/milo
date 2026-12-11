package com.milo.controller;

import com.milo.dto.comun.PaginaResponse;
import com.milo.dto.notificacion.NotificacionResponse;
import com.milo.service.NotificacionSimuladaService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bandeja de emails simulados (docs/03 §3): CLIENTE ve los suyos, ADMIN los de su negocio,
 * OWNER todos. Paginada ({@code pagina} desde 0, {@code tamanio} por defecto 20, máximo 100).
 */
@RestController
@RequestMapping("/api/v1/notificaciones-simuladas")
@PreAuthorize("hasAnyRole('CLIENTE', 'ADMIN', 'OWNER')")
@RequiredArgsConstructor
public class NotificacionSimuladaController {

    private final NotificacionSimuladaService notificacionService;

    @GetMapping
    public PaginaResponse<NotificacionResponse> listar(@RequestParam(required = false) Integer pagina,
            @RequestParam(required = false) Integer tamanio) {
        return notificacionService.listar(pagina, tamanio);
    }
}
