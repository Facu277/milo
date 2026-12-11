package com.milo.controller;

import com.milo.dto.agenda.DisponibilidadResponse;
import com.milo.dto.auth.AuthResponse;
import com.milo.dto.negocio.RegistroNegocioRequest;
import com.milo.dto.publico.NegocioPublicoResponse;
import com.milo.dto.publico.PrestadorPublicoResponse;
import com.milo.dto.publico.ServicioPublicoResponse;
import com.milo.service.AgendaService;
import com.milo.service.EmpleadoService;
import com.milo.service.NegocioService;
import com.milo.service.ServicioService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Portal público de reservas (sin autenticación): solo negocios HABILITADOS y datos públicos.
 * Un negocio deshabilitado o inexistente responde 404.
 */
@RestController
@RequestMapping("/api/v1/publico")
@RequiredArgsConstructor
public class PublicoController {

    private final NegocioService negocioService;
    private final ServicioService servicioService;
    private final EmpleadoService empleadoService;
    private final AgendaService agendaService;

    /** Alta de negocio + su ADMIN con consentimiento Ley 25.326; devuelve el token del ADMIN. */
    @PostMapping("/registro-negocio")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse registrarNegocio(@Valid @RequestBody RegistroNegocioRequest request) {
        return negocioService.registrarNegocio(request);
    }

    @GetMapping("/negocios")
    public List<NegocioPublicoResponse> listarNegocios() {
        return negocioService.listarNegociosPublicos();
    }

    @GetMapping("/negocios/{negocioId}")
    public NegocioPublicoResponse obtenerNegocio(@PathVariable UUID negocioId) {
        return negocioService.obtenerNegocioPublico(negocioId);
    }

    @GetMapping("/negocios/{negocioId}/servicios")
    public List<ServicioPublicoResponse> listarServicios(@PathVariable UUID negocioId) {
        return servicioService.listarPublicos(negocioId);
    }

    @GetMapping("/negocios/{negocioId}/servicios/{servicioId}/empleados")
    public List<PrestadorPublicoResponse> listarPrestadores(@PathVariable UUID negocioId,
            @PathVariable UUID servicioId) {
        return empleadoService.listarPrestadoresPublicos(negocioId, servicioId);
    }

    /**
     * Slots libres para una fecha ({@code yyyy-MM-dd}). {@code empleadoId} opcional: sin él,
     * cualquier prestador habilitado.
     */
    @GetMapping("/negocios/{negocioId}/servicios/{servicioId}/disponibilidad")
    public DisponibilidadResponse disponibilidad(@PathVariable UUID negocioId,
            @PathVariable UUID servicioId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) UUID empleadoId) {
        return agendaService.calcularDisponibilidad(negocioId, servicioId, empleadoId, fecha);
    }
}
