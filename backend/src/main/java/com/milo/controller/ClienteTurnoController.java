package com.milo.controller;

import com.milo.dto.turno.CancelacionClienteRequest;
import com.milo.dto.turno.ReprogramacionRequest;
import com.milo.dto.turno.ReservaRequest;
import com.milo.dto.turno.TurnoResponse;
import com.milo.service.CancelacionService;
import com.milo.service.TurnoService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * "Mis Turnos" del CLIENTE autenticado: reserva (checkout con bloqueo de 10 min), consulta,
 * reprogramación y cancelación. El cliente sale del JWT; un turno ajeno responde 404.
 */
@RestController
@RequestMapping("/api/v1/clientes/me/turnos")
@PreAuthorize("hasRole('CLIENTE')")
@RequiredArgsConstructor
public class ClienteTurnoController {

    private final TurnoService turnoService;
    private final CancelacionService cancelacionService;

    /** Inicia el checkout: turno PENDIENTE_PAGO con {@code bloqueoExpiraEn = now + 10 min}. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TurnoResponse reservar(@Valid @RequestBody ReservaRequest request) {
        return turnoService.iniciarReserva(request);
    }

    @GetMapping
    public List<TurnoResponse> listar() {
        return turnoService.listarMisTurnos();
    }

    @GetMapping("/{turnoId}")
    public TurnoResponse obtener(@PathVariable UUID turnoId) {
        return turnoService.obtenerMiTurno(turnoId);
    }

    /** Reprograma (>= 48 hs, o sin regla tras una emergencia del negocio); devuelve el turno NUEVO. */
    @PostMapping("/{turnoId}/reprogramar")
    @ResponseStatus(HttpStatus.CREATED)
    public TurnoResponse reprogramar(@PathVariable UUID turnoId, @Valid @RequestBody ReprogramacionRequest request) {
        return cancelacionService.reprogramarPorCliente(turnoId, request);
    }

    /**
     * Cancelación definitiva sin devolución (requiere {@code aceptoNoReembolso = true}). Si el
     * turno espera la decisión del cliente tras una emergencia del negocio, reembolsa el 100 % y
     * el cuerpo es opcional. Un checkout {@code PENDIENTE_PAGO} se cancela sin cuerpo y libera el
     * horario al instante ("Cancelar reserva" antes de pagar).
     */
    @PostMapping("/{turnoId}/cancelar")
    public TurnoResponse cancelar(@PathVariable UUID turnoId,
            @RequestBody(required = false) CancelacionClienteRequest request) {
        return cancelacionService.cancelarPorCliente(turnoId, request);
    }

    /** Tras una emergencia del negocio: cancelar con reembolso del 100 %. */
    @PostMapping("/{turnoId}/cancelar-con-reembolso")
    public TurnoResponse cancelarConReembolso(@PathVariable UUID turnoId) {
        return cancelacionService.cancelarConReembolso(turnoId);
    }
}
