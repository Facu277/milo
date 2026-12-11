package com.milo.controller;

import com.milo.domain.enums.EstadoTurno;
import com.milo.dto.turno.MotivoCancelacionRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.service.CancelacionService;
import com.milo.service.TurnoService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Turnos propios del prestador autenticado (EMPLEADO, o ADMIN que presta): vista aislada,
 * cambio a EN_CURSO / FINALIZADO y cancelación por emergencia. El turno de un compañero
 * responde 404.
 */
@RestController
@RequestMapping("/api/v1/empleado/turnos")
@PreAuthorize("hasAnyRole('EMPLEADO', 'ADMIN')")
@RequiredArgsConstructor
public class EmpleadoTurnoController {

    private final TurnoService turnoService;
    private final CancelacionService cancelacionService;

    /** Por defecto desde hoy y los próximos 14 días. */
    @GetMapping
    public List<TurnoResponse> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) EstadoTurno estado) {
        return turnoService.listarTurnosPropios(desde, hasta, estado);
    }

    @GetMapping("/{turnoId}")
    public TurnoResponse obtener(@PathVariable UUID turnoId) {
        return turnoService.obtenerTurnoPropio(turnoId);
    }

    @PostMapping("/{turnoId}/en-curso")
    public TurnoResponse marcarEnCurso(@PathVariable UUID turnoId) {
        return turnoService.marcarEnCursoPropio(turnoId);
    }

    @PostMapping("/{turnoId}/finalizar")
    public TurnoResponse finalizar(@PathVariable UUID turnoId) {
        return turnoService.finalizarPropio(turnoId);
    }

    /** Emergencia / imprevisto: motivo obligatorio, dispara el Email 3 al cliente. */
    @PostMapping("/{turnoId}/cancelar-emergencia")
    public TurnoResponse cancelarPorEmergencia(@PathVariable UUID turnoId,
            @Valid @RequestBody MotivoCancelacionRequest request) {
        return cancelacionService.cancelarPorEmergencia(turnoId, request);
    }
}
