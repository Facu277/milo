package com.milo.service;

import com.milo.domain.entity.NotificacionSimulada;
import com.milo.dto.notificacion.AccionNotificacion;
import com.milo.repository.NotificacionSimuladaRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Implementación MVP de {@link NotificacionProvider}: guarda el email en la bandeja simulada
 * ({@code notificaciones_simuladas}). Usa {@code saveAndFlush} para que una violación de
 * {@code uk_notificaciones_recordatorio_48hs} salte acá y no al commit.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BandejaSimuladaNotificacionProvider implements NotificacionProvider {

    static final int MAX_ASUNTO = 255;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final NotificacionSimuladaRepository notificacionRepository;

    @Override
    public void enviar(MensajeNotificacion mensaje) {
        NotificacionSimulada n = new NotificacionSimulada();
        n.setNegocio(mensaje.negocio());
        n.setTurno(mensaje.turno());
        n.setDestinatarioEmail(mensaje.destinatarioEmail());
        n.setTipoEvento(mensaje.tipo());
        n.setAsunto(FormatoTexto.recortar(mensaje.asunto(), MAX_ASUNTO));
        n.setCuerpoHtml(mensaje.cuerpoHtml());
        n.setAccionesJson(serializar(mensaje.acciones()));
        NotificacionSimulada guardada = notificacionRepository.saveAndFlush(n);
        log.info("Email simulado {} tipo={} negocio={} turno={}", guardada.getId(), mensaje.tipo(),
                mensaje.negocio().getId(), mensaje.turno() != null ? mensaje.turno().getId() : null);
    }

    static String serializar(List<AccionNotificacion> acciones) {
        return JSON.writeValueAsString(acciones == null ? List.of() : acciones);
    }

    static List<AccionNotificacion> deserializar(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        return List.of(JSON.readValue(json, AccionNotificacion[].class));
    }
}
