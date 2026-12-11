package com.milo.controller;

import com.milo.dto.comun.CambioActivoRequest;
import com.milo.dto.empleado.EmpleadoActualizarRequest;
import com.milo.dto.empleado.EmpleadoCrearRequest;
import com.milo.dto.empleado.EmpleadoResponse;
import com.milo.dto.empleado.ServicioAsignadoResponse;
import com.milo.service.EmpleadoService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Usuarios del negocio (ADMIN / EMPLEADO) y sus servicios habilitados. */
@RestController
@RequestMapping("/api/v1/admin/empleados")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminEmpleadoController {

    private final EmpleadoService empleadoService;

    @GetMapping
    public List<EmpleadoResponse> listar() {
        return empleadoService.listar();
    }

    @GetMapping("/{empleadoId}")
    public EmpleadoResponse obtener(@PathVariable UUID empleadoId) {
        return empleadoService.obtener(empleadoId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmpleadoResponse crear(@Valid @RequestBody EmpleadoCrearRequest request) {
        return empleadoService.crear(request);
    }

    @PutMapping("/{empleadoId}")
    public EmpleadoResponse actualizar(@PathVariable UUID empleadoId,
            @Valid @RequestBody EmpleadoActualizarRequest request) {
        return empleadoService.actualizar(empleadoId, request);
    }

    /** Activar / desactivar (baja lógica). */
    @PatchMapping("/{empleadoId}/estado")
    public EmpleadoResponse cambiarActivo(@PathVariable UUID empleadoId,
            @Valid @RequestBody CambioActivoRequest request) {
        return empleadoService.cambiarActivo(empleadoId, request.activo());
    }

    @GetMapping("/{empleadoId}/servicios")
    public List<ServicioAsignadoResponse> listarServicios(@PathVariable UUID empleadoId) {
        return empleadoService.listarServicios(empleadoId);
    }

    /** Habilita al empleado para el servicio (idempotente). */
    @PutMapping("/{empleadoId}/servicios/{servicioId}")
    public List<ServicioAsignadoResponse> asignarServicio(@PathVariable UUID empleadoId,
            @PathVariable UUID servicioId) {
        return empleadoService.asignarServicio(empleadoId, servicioId);
    }

    /** Quita la habilitación (y las franjas de agenda atadas a ese servicio). */
    @DeleteMapping("/{empleadoId}/servicios/{servicioId}")
    public List<ServicioAsignadoResponse> quitarServicio(@PathVariable UUID empleadoId,
            @PathVariable UUID servicioId) {
        return empleadoService.quitarServicio(empleadoId, servicioId);
    }
}
