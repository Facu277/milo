package com.milo.controller;

import com.milo.dto.owner.CambioEstadoNegocioRequest;
import com.milo.dto.owner.MetricasGlobalesResponse;
import com.milo.dto.owner.NegocioDetalleOwnerResponse;
import com.milo.dto.owner.NegocioResumenOwnerResponse;
import com.milo.service.OwnerService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Gobernanza de la plataforma (rol OWNER). */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
public class OwnerController {

    private final OwnerService ownerService;

    @GetMapping("/negocios")
    public List<NegocioResumenOwnerResponse> listarNegocios() {
        return ownerService.listarNegocios();
    }

    @GetMapping("/negocios/{negocioId}")
    public NegocioDetalleOwnerResponse obtenerNegocio(@PathVariable UUID negocioId) {
        return ownerService.obtenerNegocio(negocioId);
    }

    /** Habilitar / deshabilitar (motivo obligatorio al deshabilitar). */
    @PatchMapping("/negocios/{negocioId}/estado")
    public NegocioDetalleOwnerResponse cambiarEstado(@PathVariable UUID negocioId,
            @Valid @RequestBody CambioEstadoNegocioRequest request) {
        return ownerService.cambiarEstado(negocioId, request);
    }

    @GetMapping("/metricas")
    public MetricasGlobalesResponse metricas() {
        return ownerService.obtenerMetricasGlobales();
    }
}
