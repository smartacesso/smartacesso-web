package br.com.startjob.acesso.entrypoint.websocket.handler;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.entrypoint.websocket.service.DesktopWebSocketSyncService;
import br.com.startjob.acesso.entrypoint.websocket.session.DesktopWebSocketSessionRegistry;
import br.com.startjob.acesso.entrypoint.websocket.session.InventarioHikvisionRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

class LiberacaoWebSocketHandlerTest {

    @Test
    @DisplayName("Inventário da estação dirige a liberação; câmera desconhecida vai à principal; sem canal é false")
    void roteamento() throws Exception {
        DesktopWebSocketSessionRegistry liberacao = new DesktopWebSocketSessionRegistry("liberacao", 1024 * 1024);
        InventarioHikvisionRegistry inventario = new InventarioHikvisionRegistry();
        LiberacaoWebSocketHandler handler = new LiberacaoWebSocketHandler(liberacao, inventario, JsonMapper.builder().build());
        DesktopWebSocketSyncService servico = new DesktopWebSocketSyncService(
                new DesktopWebSocketSessionRegistry("cadastro", 1024), new DesktopWebSocketSessionRegistry("comando", 1024),
                liberacao, inventario, JsonMapper.builder().build(), new SmartAcessoProperties());

        assertThat(servico.liberarHikivision(10L, "CAM-1")).isFalse();

        List<String> principal = new ArrayList<>();
        List<String> sede2 = new ArrayList<>();
        WebSocketSession p = sessao("p", 100L, true, principal);
        WebSocketSession s = sessao("s", 200L, false, sede2);
        handler.afterConnectionEstablished(p);
        handler.afterConnectionEstablished(s);
        handler.handleTextMessage(s, new TextMessage("[{\"devName\":\"Portão sede 2\",\"devIndex\":\"CAM-9\"}]"));

        assertThat(servico.liberarHikivision(10L, "CAM-9")).isTrue();
        assertThat(servico.liberarHikivision(10L, "CAM-1")).isTrue();
        assertThat(sede2).containsExactly("CAM-9");
        assertThat(principal).containsExactly("CAM-1");

        inventario.removerEstacao("10", 200L);
        assertThat(inventario.estacaoDoDispositivo("10", "CAM-9")).isNull();
    }

    private static WebSocketSession sessao(String id, Long usuarioId, boolean principal, List<String> enviados)
            throws Exception {
        WebSocketSession session = mock(WebSocketSession.class);
        Map<String, Object> attrs = new HashMap<>();
        attrs.put(DesktopWebSocketSessionRegistry.ATTR_CLIENTE_ID, "10");
        attrs.put(DesktopWebSocketSessionRegistry.ATTR_USUARIO_ID, usuarioId);
        attrs.put(DesktopWebSocketSessionRegistry.ATTR_PRINCIPAL, principal);
        lenient().when(session.getId()).thenReturn(id);
        lenient().when(session.getAttributes()).thenReturn(attrs);
        lenient().when(session.isOpen()).thenReturn(true);
        lenient().doAnswer(inv -> {
            enviados.add(((TextMessage) inv.getArgument(0)).getPayload());
            return null;
        }).when(session).sendMessage(any(TextMessage.class));
        return session;
    }
}
