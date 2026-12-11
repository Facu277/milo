package com.milo.service;

import com.milo.config.security.AuthContext;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.ClienteNegocio;
import com.milo.domain.entity.Turno;
import com.milo.dto.cliente.ClienteCarteraDetalleResponse;
import com.milo.dto.cliente.ClienteCarteraResponse;
import com.milo.dto.cliente.NotasInternasRequest;
import com.milo.exception.RecursoNoEncontradoException;
import com.milo.exception.ReglaNegocioException;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.projection.ResumenTurnosCliente;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cartera de clientes del ADMIN (docs/01 §2.2, Ley 25.326 arts. 4 y 10).
 *
 * <ul>
 *   <li>Solo clientes vinculados al negocio del JWT en {@code cliente_negocio}; cualquier
 *       otro cliente responde 404 (no se revela si existe en otro negocio).</li>
 *   <li>El historial incluye únicamente turnos de este negocio.</li>
 *   <li>Clientes anonimizados (supresión ARCO): sin email, teléfono ni notas, y sus notas no
 *       se pueden editar.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class CarteraClienteService {

    public static final String CODIGO_CLIENTE_ANONIMIZADO = "CLIENTE_ANONIMIZADO";
    /** Mismo literal que aplica la supresión ARCO (docs/04 §1.5). */
    public static final String NOMBRE_ANONIMIZADO = "Usuario Anonimizado";

    private final ClienteNegocioRepository clienteNegocioRepository;
    private final TurnoRepository turnoRepository;
    private final AuthContext authContext;

    @Transactional(readOnly = true)
    public List<ClienteCarteraResponse> listar() {
        UUID negocioId = authContext.negocioIdActual();
        Map<UUID, ResumenTurnosCliente> resumen = turnoRepository.resumirPorCliente(negocioId).stream()
                .collect(Collectors.toMap(ResumenTurnosCliente::getClienteId, Function.identity()));
        return clienteNegocioRepository.findCarteraDeNegocio(negocioId).stream()
                .map(cn -> aResponse(cn, resumen.get(cn.getCliente().getId())))
                .toList();
    }

    /** @throws RecursoNoEncontradoException (404) cliente fuera de la cartera del negocio */
    @Transactional(readOnly = true)
    public ClienteCarteraDetalleResponse obtener(UUID clienteId) {
        UUID negocioId = authContext.negocioIdActual();
        return detalle(negocioId, buscarEnCartera(negocioId, clienteId));
    }

    /**
     * @throws RecursoNoEncontradoException (404) cliente fuera de la cartera del negocio
     * @throws ReglaNegocioException        (422) cliente anonimizado
     */
    @Transactional
    public ClienteCarteraDetalleResponse actualizarNotas(UUID clienteId, NotasInternasRequest request) {
        UUID negocioId = authContext.negocioIdActual();
        ClienteNegocio vinculo = buscarEnCartera(negocioId, clienteId);
        if (vinculo.getCliente().isAnonimizado()) {
            throw new ReglaNegocioException(CODIGO_CLIENTE_ANONIMIZADO,
                    "El cliente ejerció su derecho de supresión: no se pueden registrar notas sobre él.");
        }
        vinculo.setNotasInternas(Textos.limpiar(request.notasInternas()));
        return detalle(negocioId, clienteNegocioRepository.save(vinculo));
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private ClienteNegocio buscarEnCartera(UUID negocioId, UUID clienteId) {
        return clienteNegocioRepository.findEnCartera(negocioId, clienteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente no encontrado en la cartera del negocio."));
    }

    private ClienteCarteraDetalleResponse detalle(UUID negocioId, ClienteNegocio vinculo) {
        UUID clienteId = vinculo.getCliente().getId();
        List<Turno> turnos = turnoRepository.findHistorialDeCliente(negocioId, clienteId);
        ResumenTurnosCliente resumen = turnoRepository.resumirPorCliente(negocioId).stream()
                .filter(r -> r.getClienteId().equals(clienteId))
                .findFirst()
                .orElse(null);
        List<ClienteCarteraDetalleResponse.TurnoHistorial> historial = turnos.stream()
                .map(t -> new ClienteCarteraDetalleResponse.TurnoHistorial(t.getId(), t.getCodigoReserva(),
                        t.getFecha(), t.getHoraInicio(), t.getHoraFin(), t.getServicio().getId(),
                        t.getServicio().getNombre(), t.getEmpleado().getId(), t.getEmpleado().getNombreCompleto(),
                        t.getEstado(), t.getMontoArs(), t.getMetodoPago(), t.getCanceladoPor(),
                        t.getMotivoCancelacion(), t.isReembolsado()))
                .toList();
        return new ClienteCarteraDetalleResponse(aResponse(vinculo, resumen), historial);
    }

    private static ClienteCarteraResponse aResponse(ClienteNegocio vinculo, ResumenTurnosCliente resumen) {
        Cliente c = vinculo.getCliente();
        boolean anonimizado = c.isAnonimizado();
        return new ClienteCarteraResponse(
                c.getId(),
                anonimizado ? NOMBRE_ANONIMIZADO : c.getNombreCompleto(),
                anonimizado ? null : c.getEmail(),
                anonimizado ? null : c.getTelefono(),
                anonimizado,
                vinculo.getPrimerTurnoAt(),
                resumen != null && resumen.getTotalTurnos() != null ? resumen.getTotalTurnos() : 0L,
                resumen != null ? resumen.getUltimoTurno() : null,
                anonimizado ? null : vinculo.getNotasInternas());
    }
}
