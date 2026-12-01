package br.com.startjob.acesso.entrypoint.websocket.handler;

import br.com.startjob.acesso.entrypoint.websocket.session.DesktopWebSocketSessionRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Handler do canal de cadastro em tempo real ({@code /ws/cadastro/{clienteId}} e alias legado
 * {@code /ws/local/{clienteId}}).
 */
@Slf4j
@Component
public class CadastroWebSocketHandler extends TextWebSocketHandler {

    private final DesktopWebSocketSessionRegistry cadastroSessionRegistry;

    public CadastroWebSocketHandler(
            @Qualifier("cadastroSessionRegistry") DesktopWebSocketSessionRegistry cadastroSessionRegistry
    ) {
        this.cadastroSessionRegistry = cadastroSessionRegistry;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String clienteId = DesktopWebSocketSessionRegistry.clienteIdOf(session);
        if (clienteId == null || clienteId.isBlank()) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("clienteId ausente"));
            return;
        }
        cadastroSessionRegistry.onOpen(clienteId, session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String clienteId = DesktopWebSocketSessionRegistry.clienteIdOf(session);
        String payload = message.getPayload();
        cadastroSessionRegistry.onMessage(session, payload);
        log.info("Retorno de cadastro recebido do cliente {}: {}", clienteId, payload);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String clienteId = DesktopWebSocketSessionRegistry.clienteIdOf(session);
        cadastroSessionRegistry.onClose(clienteId, session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        String clienteId = DesktopWebSocketSessionRegistry.clienteIdOf(session);
        log.warn("Erro de transporte WS cadastro clienteId={} session={}: {}",
                clienteId, session.getId(), exception.getMessage());
        cadastroSessionRegistry.onClose(clienteId, session);
    }
}
