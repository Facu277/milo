package com.milo.controller;

import com.milo.dto.pago.ComprobanteTransferenciaRequest;
import com.milo.dto.pago.DatosTransferenciaResponse;
import com.milo.dto.pago.PagoMercadoPagoRequest;
import com.milo.dto.pago.PagoResponse;
import com.milo.service.PagoSimuladoService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Pagos simulados del MVP (docs/03 §1). Solo el CLIENTE dueño del turno. */
@RestController
@RequestMapping("/api/v1/pagos")
@PreAuthorize("hasRole('CLIENTE')")
@RequiredArgsConstructor
public class PagoSimuladoController {

    private final PagoSimuladoService pagoSimuladoService;

    /** {@code APROBADO} confirma el turno; {@code RECHAZADO} lo deja PENDIENTE_PAGO (200 con el resultado). */
    @PostMapping("/mercadopago/simular")
    public PagoResponse simularMercadoPago(@Valid @RequestBody PagoMercadoPagoRequest request) {
        return pagoSimuladoService.pagarConMercadoPago(request);
    }

    /**
     * CBU, alias, nombre del negocio y monto para transferir. Solo el titular de un turno
     * {@code PENDIENTE_PAGO} con bloqueo vigente; 409 {@code TRANSFERENCIA_NO_DISPONIBLE} si el
     * negocio no tiene CBU ni alias (la UI ofrece solo Mercado Pago).
     */
    @GetMapping("/transferencia/datos/{turnoId}")
    public DatosTransferenciaResponse datosTransferencia(@PathVariable UUID turnoId) {
        return pagoSimuladoService.datosTransferencia(turnoId);
    }

    /** Comprobante por metadatos JSON ({@code nombreArchivo}, {@code tipoContenido}). */
    @PostMapping(value = "/transferencia/comprobante", consumes = MediaType.APPLICATION_JSON_VALUE)
    public PagoResponse comprobanteJson(@Valid @RequestBody ComprobanteTransferenciaRequest request) {
        return pagoSimuladoService.registrarComprobanteTransferencia(request);
    }

    /** Comprobante como archivo ({@code multipart/form-data}): solo se guarda el nombre, no el contenido. */
    @PostMapping(value = "/transferencia/comprobante", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PagoResponse comprobanteArchivo(@RequestParam("turnoId") UUID turnoId,
            @RequestPart("archivo") MultipartFile archivo) {
        return pagoSimuladoService.registrarComprobanteTransferencia(
                new ComprobanteTransferenciaRequest(turnoId, archivo.getOriginalFilename(), archivo.getContentType()));
    }
}
