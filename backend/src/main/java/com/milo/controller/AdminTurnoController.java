package com.milo.controller;

import com.milo.domain.enums.EstadoTurno;
import com.milo.dto.notificacion.RecordatorioSimulacionResponse;
import com.milo.dto.turno.MotivoCancelacionRequest;
import com.milo.dto.turno.ReasignacionEmpleadoRequest;
import com.milo.dto.turno.TurnoManualRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.service.CancelacionService;
import com.milo.service.Recordatorio48HsService;
import com.milo.service.TurnoService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Turnos del negocio del ADMIN (negocio del JWT): agenda global con filtros, alta manual,
 * reasignación, cambios de estado y cancelación con motivo. Un turno de otro negocio responde 404.
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminTurnoController {

    private final TurnoService turnoService;
    private final CancelacionService cancelacionService;
    private final Recordatorio48HsService recordatorioService;

    /** {@code fecha} tiene prioridad sobre {@code desde/hasta}; por defecto hoy + 7 días. */
    @GetMapping("/turnos")
    public List<TurnoResponse> agenda(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) UUID empleadoId,
            @RequestParam(required = false) EstadoTurno estado) {
        return turnoService.listarAgendaNegocio(fecha, desde, hasta, empleadoId, estado);
    }

    @GetMapping("/turnos/{turnoId}")
    public TurnoResponse obtener(@PathVariable UUID turnoId) {
        return turnoService.obtenerTurnoNegocio(turnoId);
    }

    /** Alta manual para un cliente de la cartera: nace CONFIRMADO con el medio de pago informado. */
    @PostMapping("/turnos")
    @ResponseStatus(HttpStatus.CREATED)
    public TurnoResponse crearManual(@Valid @RequestBody TurnoManualRequest request) {
        return turnoService.crearTurnoManual(request);
    }

    @PatchMapping("/turnos/{turnoId}/empleado")
    public TurnoResponse reasignar(@PathVariable UUID turnoId, @Valid @RequestBody ReasignacionEmpleadoRequest request) {
        return turnoService.reasignarEmpleado(turnoId, request);
    }

    @PostMapping("/turnos/{turnoId}/en-curso")
    public TurnoResponse marcarEnCurso(@PathVariable UUID turnoId) {
        return turnoService.marcarEnCursoNegocio(turnoId);
    }

    @PostMapping("/turnos/{turnoId}/finalizar")
    public TurnoResponse finalizar(@PathVariable UUID turnoId) {
        return turnoService.finalizarNegocio(turnoId);
    }

    @PostMapping("/turnos/{turnoId}/cancelar")
    public TurnoResponse cancelar(@PathVariable UUID turnoId, @Valid @RequestBody MotivoCancelacionRequest request) {
        return cancelacionService.cancelarPorAdmin(turnoId, request);
    }

    /**
     * "Simular disparo recordatorio 48 hs" (docs/03 §3.2) para el negocio del ADMIN: sin
     * {@code turnoId}, la ventana {@code (now + 48 h, now + 49 h]}; con {@code turnoId}, ese
     * turno puntual si faltan {@code >= 48 hs}.
     */
    @PostMapping("/notificaciones/recordatorio-48hs/simular")
    public RecordatorioSimulacionResponse simularRecordatorio(@RequestParam(required = false) UUID turnoId) {
        return recordatorioService.simularDisparo(turnoId);
    }
}
