package br.com.startjob.acesso.entrypoint.websocket.handler;

import br.com.startjob.acesso.entrypoint.websocket.dto.WebSocketComandoDTO;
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

/**
 * Handler do canal de comandos operacionais ({@code /ws/comando/{clienteId}}).
 * <p>
 * Além de correlacionar ACKs por {@code requestId}, retransmite em fan-out
 * mensagens {@code ACCESS_NOTIFICATION} para as demais estações da mesma unidade.
 */
@Slf4j
@Component
public class ComandoWebSocketHandler extends TextWebSocketHandler {

    private final DesktopWebSocketSessionRegistry comandoSessionRegistry;
    private final ObjectMapper objectMapper;
    private final InventarioHikvisionRegistry inventarioHikvision;

    public ComandoWebSocketHandler(
            @Qualifier("comandoSessionRegistry") DesktopWebSocketSessionRegistry comandoSessionRegistry,
            ObjectMapper objectMapper,
            InventarioHikvisionRegistry inventarioHikvision
    ) {
        this.comandoSessionRegistry = comandoSessionRegistry;
        this.objectMapper = objectMapper;
        this.inventarioHikvision = inventarioHikvision;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String clienteId = DesktopWebSocketSessionRegistry.clienteIdOf(session);
        if (clienteId == null || clienteId.isBlank()) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("clienteId ausente"));
            return;
        }
        comandoSessionRegistry.onOpen(clienteId, session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String clienteId = DesktopWebSocketSessionRegistry.clienteIdOf(session);
        String payload = message.getPayload();
        if (isAccessNotification(payload)) {
            comandoSessionRegistry.broadcastExceptSession(clienteId, session, payload);
            log.info("Fan-out ACCESS_NOTIFICATION clienteId={} origem={}", clienteId, session.getId());
            return;
        }
        comandoSessionRegistry.onMessage(session, payload);
        log.info("Retorno de comando recebido do cliente {}: {}", clienteId, payload);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String clienteId = DesktopWebSocketSessionRegistry.clienteIdOf(session);
        comandoSessionRegistry.onClose(clienteId, session);
        // A estação saiu: as câmeras dela deixam de receber liberação dirigida (legado: removerEstacao).
        inventarioHikvision.removerEstacao(clienteId, DesktopWebSocketSessionRegistry.usuarioIdOf(session));
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        String clienteId = DesktopWebSocketSessionRegistry.clienteIdOf(session);
        log.warn("Erro de transporte WS comando clienteId={} session={}: {}",
                clienteId, session.getId(), exception.getMessage());
        comandoSessionRegistry.onClose(clienteId, session);
    }

    boolean isAccessNotification(String message) {
        if (message == null || message.isBlank() || !message.contains(WebSocketComandoDTO.ACCESS_NOTIFICATION)) {
            return false;
        }
        try {
            JsonNode node = objectMapper.readTree(message);
            if (node == null || !node.isObject() || !node.has("action") || !node.has("payload")) {
                return false;
            }
            JsonNode action = node.get("action");
            return action != null && !action.isNull()
                    && WebSocketComandoDTO.ACCESS_NOTIFICATION.equalsIgnoreCase(action.asString());
        } catch (Exception e) {
            return false;
        }
    }
}
