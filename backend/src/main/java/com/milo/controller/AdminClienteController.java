package com.milo.controller;

import com.milo.dto.cliente.ClienteCarteraDetalleResponse;
import com.milo.dto.cliente.ClienteCarteraResponse;
import com.milo.dto.cliente.NotasInternasRequest;
import com.milo.service.CarteraClienteService;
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

/** Cartera de clientes del negocio (solo vinculados en cliente_negocio). */
@RestController
@RequestMapping("/api/v1/admin/clientes")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminClienteController {

    private final CarteraClienteService carteraClienteService;

    @GetMapping
    public List<ClienteCarteraResponse> listar() {
        return carteraClienteService.listar();
    }

    @GetMapping("/{clienteId}")
    public ClienteCarteraDetalleResponse obtener(@PathVariable UUID clienteId) {
        return carteraClienteService.obtener(clienteId);
    }

    @PatchMapping("/{clienteId}/notas")
    public ClienteCarteraDetalleResponse actualizarNotas(@PathVariable UUID clienteId,
            @Valid @RequestBody NotasInternasRequest request) {
        return carteraClienteService.actualizarNotas(clienteId, request);
    }
}
