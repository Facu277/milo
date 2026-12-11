package com.milo.controller;

import com.milo.dto.agenda.AgendaFranjaRequest;
import com.milo.dto.agenda.AgendaFranjaResponse;
import com.milo.service.AgendaService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Agendas de los empleados del negocio del ADMIN autenticado. */
@RestController
@RequestMapping("/api/v1/admin/agendas")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminAgendaController {

    private final AgendaService agendaService;

    /** {@code ?empleadoId=} opcional: sin él, todas las franjas del negocio. */
    @GetMapping
    public List<AgendaFranjaResponse> listar(@RequestParam(required = false) UUID empleadoId) {
        return agendaService.listarAgendasNegocio(empleadoId);
    }

    /** Alta de una franja para el empleado {@code ?empleadoId=} (validado contra el negocio del token). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AgendaFranjaResponse crear(@RequestParam UUID empleadoId, @Valid @RequestBody AgendaFranjaRequest request) {
        return agendaService.crearFranjaAdmin(empleadoId, request);
    }

    @PutMapping("/{agendaId}")
    public AgendaFranjaResponse actualizar(@PathVariable UUID agendaId,
            @Valid @RequestBody AgendaFranjaRequest request) {
        return agendaService.actualizarFranjaAdmin(agendaId, request);
    }

    @DeleteMapping("/{agendaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable UUID agendaId) {
        agendaService.eliminarFranjaAdmin(agendaId);
    }
}
