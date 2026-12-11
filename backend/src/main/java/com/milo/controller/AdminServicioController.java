package com.milo.controller;

import com.milo.dto.comun.CambioActivoRequest;
import com.milo.dto.servicio.ServicioRequest;
import com.milo.dto.servicio.ServicioResponse;
import com.milo.service.ServicioService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** CRUD de servicios del negocio del ADMIN autenticado. Servicios de otro negocio: 404. */
@RestController
@RequestMapping("/api/v1/admin/servicios")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminServicioController {

    private final ServicioService servicioService;

    /** {@code ?activo=true|false} filtra; sin parámetro, todos. */
    @GetMapping
    public List<ServicioResponse> listar(@RequestParam(required = false) Boolean activo) {
        return servicioService.listar(activo);
    }

    @GetMapping("/{servicioId}")
    public ServicioResponse obtener(@PathVariable UUID servicioId) {
        return servicioService.obtener(servicioId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ServicioResponse crear(@Valid @RequestBody ServicioRequest request) {
        return servicioService.crear(request);
    }

    @PutMapping("/{servicioId}")
    public ServicioResponse actualizar(@PathVariable UUID servicioId, @Valid @RequestBody ServicioRequest request) {
        return servicioService.actualizar(servicioId, request);
    }

    /** Activar / desactivar. */
    @PatchMapping("/{servicioId}/estado")
    public ServicioResponse cambiarActivo(@PathVariable UUID servicioId,
            @Valid @RequestBody CambioActivoRequest request) {
        return servicioService.cambiarActivo(servicioId, request.activo());
    }

    /** Baja lógica ({@code activo = false}); el servicio sigue existiendo para el historial. */
    @DeleteMapping("/{servicioId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void darDeBaja(@PathVariable UUID servicioId) {
        servicioService.cambiarActivo(servicioId, false);
    }
}
