package com.milo.controller;

import com.milo.dto.privacidad.ExportacionDatosResponse;
import com.milo.dto.privacidad.RectificacionDatosRequest;
import com.milo.dto.privacidad.RectificacionDatosResponse;
import com.milo.dto.privacidad.SupresionDatosRequest;
import com.milo.dto.privacidad.SupresionDatosResponse;
import com.milo.service.PrivacidadArcoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Derechos ARCO del CLIENTE autenticado sobre sus propios datos (Ley 25.326 arts. 14 y 16,
 * docs/04 §1.5). El titular sale del JWT; no hay ids en la ruta.
 */
@RestController
@RequestMapping("/api/v1/clientes/me/privacidad")
@PreAuthorize("hasRole('CLIENTE')")
@RequiredArgsConstructor
public class ClientePrivacidadController {

    private final PrivacidadArcoService privacidadArcoService;

    /** Acceso: JSON con todos sus datos personales, vínculos, turnos y notificaciones. */
    @GetMapping("/exportar")
    public ExportacionDatosResponse exportar() {
        return privacidadArcoService.exportar();
    }

    /** Rectificación de nombre, teléfono, email y/o DNI. Si cambia el email devuelve un token nuevo. */
    @PatchMapping("/rectificar")
    public RectificacionDatosResponse rectificar(@Valid @RequestBody RectificacionDatosRequest request) {
        return privacidadArcoService.rectificar(request);
    }

    /** Supresión: anonimización irreversible. Requiere {@code {"confirmo": true}}. */
    @DeleteMapping("/suprimir")
    public SupresionDatosResponse suprimir(@Valid @RequestBody SupresionDatosRequest request) {
        return privacidadArcoService.suprimir(request);
    }
}
