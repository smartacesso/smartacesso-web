package br.com.startjob.acesso.entrypoint.websocket.handler;

import br.com.startjob.acesso.entrypoint.websocket.session.DesktopWebSocketSessionRegistry;
import br.com.startjob.acesso.entrypoint.websocket.session.InventarioHikvisionRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * Canal {@code /ws/liberacao/{clienteId}} (WebSocketLiberacaoEndpoint do legado). A estação manda a lista das
 * câmeras Hikvision dela ({@code [{devName, devIndex}]}); a web manda, em texto puro, o deviceId a liberar.
 */
@Slf4j
@Component
public class LiberacaoWebSocketHandler extends TextWebSocketHandler {

    private final DesktopWebSocketSessionRegistry liberacaoSessionRegistry;
    private final InventarioHikvisionRegistry inventario;
    private final ObjectMapper objectMapper;

    public LiberacaoWebSocketHandler(
            @Qualifier("liberacaoSessionRegistry") DesktopWebSocketSessionRegistry liberacaoSessionRegistry,
            InventarioHikvisionRegistry inventario,
            ObjectMapper objectMapper) {
        this.liberacaoSessionRegistry = liberacaoSessionRegistry;
        this.inventario = inventario;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String clienteId = DesktopWebSocketSessionRegistry.clienteIdOf(session);
        if (clienteId == null || clienteId.isBlank()) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("clienteId ausente"));
            return;
        }
        liberacaoSessionRegistry.onOpen(clienteId, session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String clienteId = DesktopWebSocketSessionRegistry.clienteIdOf(session);
        Long usuarioId = DesktopWebSocketSessionRegistry.usuarioIdOf(session);
        List<InventarioHikvisionRegistry.Dispositivo> dispositivos = ler(message.getPayload());
        if (dispositivos != null && usuarioId != null) {
            inventario.definir(clienteId, usuarioId, dispositivos);
        }
    }

    /** Lista inválida é ignorada, como no legado. */
    List<InventarioHikvisionRegistry.Dispositivo> ler(String json) {
        try {
            JsonNode lista = objectMapper.readTree(json);
            if (lista == null || !lista.isArray()) {
                return null;
            }
            List<InventarioHikvisionRegistry.Dispositivo> r = new ArrayList<>();
            for (JsonNode d : lista) {
                if (d != null && d.isObject()) {
                    r.add(new InventarioHikvisionRegistry.Dispositivo(texto(d, "devName"), texto(d, "devIndex"), null));
                }
            }
            return r;
        } catch (RuntimeException e) {
            log.warn("Inventario Hikvision invalido no canal de liberacao: {}", e.getMessage());
            return null;
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        liberacaoSessionRegistry.onClose(DesktopWebSocketSessionRegistry.clienteIdOf(session), session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.warn("Erro de transporte WS liberacao session={}: {}", session.getId(), exception.getMessage());
        liberacaoSessionRegistry.onClose(DesktopWebSocketSessionRegistry.clienteIdOf(session), session);
    }

    private static String texto(JsonNode j, String campo) {
        JsonNode v = j.get(campo);
        return v == null || v.isNull() ? null : v.asString();
    }
}
