package com.milo.controller;

import com.milo.dto.agenda.AgendaFranjaRequest;
import com.milo.dto.agenda.AgendaFranjaResponse;
import com.milo.dto.empleado.ServicioAsignadoResponse;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Agenda propia del prestador autenticado (EMPLEADO, o ADMIN que también presta servicios).
 * El empleado sale del JWT: no se puede operar sobre la agenda de otro.
 */
@RestController
@RequestMapping("/api/v1/empleado")
@PreAuthorize("hasAnyRole('EMPLEADO', 'ADMIN')")
@RequiredArgsConstructor
public class EmpleadoAgendaController {

    private final AgendaService agendaService;

    @GetMapping("/servicios")
    public List<ServicioAsignadoResponse> misServicios() {
        return agendaService.listarMisServicios();
    }

    @GetMapping("/agenda")
    public List<AgendaFranjaResponse> miAgenda() {
        return agendaService.listarMiAgenda();
    }

    @PostMapping("/agenda")
    @ResponseStatus(HttpStatus.CREATED)
    public AgendaFranjaResponse crear(@Valid @RequestBody AgendaFranjaRequest request) {
        return agendaService.crearFranjaPropia(request);
    }

    @PutMapping("/agenda/{agendaId}")
    public AgendaFranjaResponse actualizar(@PathVariable UUID agendaId,
            @Valid @RequestBody AgendaFranjaRequest request) {
        return agendaService.actualizarFranjaPropia(agendaId, request);
    }

    @DeleteMapping("/agenda/{agendaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable UUID agendaId) {
        agendaService.eliminarFranjaPropia(agendaId);
    }
}
