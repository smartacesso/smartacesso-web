package br.com.startjob.acesso.entrypoint.websocket.session;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DesktopWebSocketSessionRegistryTest {

    @Test
    @DisplayName("Deve gerenciar multiplas estacoes, fan-out e exclusao da origem (exceptUsuarioId)")
    void deveGerenciarMultiplasEstacoesEFanOut() throws Exception {
        DesktopWebSocketSessionRegistry registry = new DesktopWebSocketSessionRegistry("cadastro", 1024 * 1024);

        List<String> sent1 = new ArrayList<>();
        List<String> sent2 = new ArrayList<>();
        WebSocketSession s1 = fakeSession("s1", "10", 100L, true, sent1);
        WebSocketSession s2 = fakeSession("s2", "10", 200L, false, sent2);

        registry.onOpen("10", s1);
        registry.onOpen("10", s2);

        assertTrue(registry.isClienteConectado("10"));
        assertTrue(registry.isPrincipalConectado("10"));
        assertTrue(registry.isPrincipalUsuario("10", 100L));
        assertFalse(registry.isPrincipalUsuario("10", 200L));
        assertEquals(2, registry.countOpen("10"));

        registry.broadcast("10", "{\"id\":1}");
        assertEquals(List.of("{\"id\":1}"), sent1);
        assertEquals(List.of("{\"id\":1}"), sent2);

        registry.broadcastExceptUsuario("10", 100L, "{\"id\":2}");
        assertEquals(1, sent1.size());
        assertEquals(List.of("{\"id\":1}", "{\"id\":2}"), sent2);
    }

    @Test
    @DisplayName("Reconexao do mesmo usuarioId deve substituir e fechar sessao anterior")
    void deveSubstituirSessaoAntigaDoMesmoUsuario() throws Exception {
        DesktopWebSocketSessionRegistry registry = new DesktopWebSocketSessionRegistry("cadastro", 1024 * 1024);

        WebSocketSession antiga = fakeSession("old", "10", 100L, true, new ArrayList<>());
        WebSocketSession nova = fakeSession("new", "10", 100L, true, new ArrayList<>());

        registry.onOpen("10", antiga);
        registry.onOpen("10", nova);

        assertEquals(1, registry.countOpen("10"));
        verify(antiga, times(1)).close(any(CloseStatus.class));
    }

    @Test
    @DisplayName("Multiplas sessoes principal=true sem estacao designada nao escolhe uma arbitraria")
    void duasPrincipaisSemDesignadaRetornaNulo() throws Exception {
        DesktopWebSocketSessionRegistry registry = new DesktopWebSocketSessionRegistry("comando", 1024 * 1024);

        registry.onOpen("10", fakeSession("s1", "10", 100L, true, new ArrayList<>()));
        registry.onOpen("10", fakeSession("s2", "10", 200L, true, new ArrayList<>()));

        assertTrue(registry.isClienteConectado("10"));
        assertFalse(registry.isPrincipalConectado("10"));
    }

    @Test
    @DisplayName("Deve correlacionar multiplos ACKs concorrentes por requestId na mesma sessao")
    void deveCorrelacionarMultiplosAcksPorRequestId() throws Exception {
        DesktopWebSocketSessionRegistry registry = new DesktopWebSocketSessionRegistry("comando", 1024 * 1024);
        List<String> enviados = Collections.synchronizedList(new ArrayList<>());
        WebSocketSession principal = fakeSession("p1", "10", 100L, true, enviados);
        registry.onOpen("10", principal);

        CompletableFuture<String> wait1 = CompletableFuture.supplyAsync(() -> {
            try {
                return registry.sendToPrincipalAndWait(
                        "10", "{\"action\":\"SYNC_ONE_FACE\",\"requestId\":\"req-1\"}", 30);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        CompletableFuture<String> wait2 = CompletableFuture.supplyAsync(() -> {
            try {
                return registry.sendToPrincipalAndWait(
                        "10", "{\"action\":\"GET_STATUS\",\"requestId\":\"req-2\"}", 30);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        // A espera e registrada antes do envio: ver as duas mensagens enviadas garante que ambas estao pendentes
        aguardarEnvios(enviados, 2);
        // Responde fora de ordem para provar correlacao independente por requestId
        registry.onMessage(principal, "{\"requestId\":\"req-2\",\"ok\":true,\"status\":\"ok\"}");
        registry.onMessage(principal, "{\"requestId\":\"req-1\",\"ok\":true,\"status\":\"ok\"}");

        assertTrue(wait1.get(30, TimeUnit.SECONDS).contains("req-1"));
        assertTrue(wait2.get(30, TimeUnit.SECONDS).contains("req-2"));
    }

    @Test
    @DisplayName("Fechamento da sessao deve falhar imediatamente esperas pendentes")
    void fechamentoDeveFalharEsperasPendentes() throws Exception {
        DesktopWebSocketSessionRegistry registry = new DesktopWebSocketSessionRegistry("cadastro", 1024 * 1024);
        List<String> enviados = Collections.synchronizedList(new ArrayList<>());
        WebSocketSession principal = fakeSession("p1", "10", 100L, true, enviados);
        registry.onOpen("10", principal);

        CompletableFuture<String> wait = CompletableFuture.supplyAsync(() -> {
            try {
                return registry.sendToPrincipalAndWait("10", "{\"id\":10}", 30);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        aguardarEnvios(enviados, 1);
        registry.onClose("10", principal);

        assertThrows(Exception.class, () -> wait.get(30, TimeUnit.SECONDS));
        assertFalse(registry.isClienteConectado("10"));
    }

    private static void aguardarEnvios(List<String> enviados, int quantidade) throws InterruptedException {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (enviados.size() < quantidade) {
            if (System.nanoTime() > limite) {
                fail("Esperava " + quantidade + " envios, houve " + enviados.size());
            }
            Thread.sleep(5);
        }
    }

    private WebSocketSession fakeSession(
            String id,
            String clienteId,
            Long usuarioId,
            boolean principal,
            List<String> sentMessages
    ) throws Exception {
        WebSocketSession session = mock(WebSocketSession.class);
        Map<String, Object> attrs = new HashMap<>();
        attrs.put(DesktopWebSocketSessionRegistry.ATTR_CLIENTE_ID, clienteId);
        attrs.put(DesktopWebSocketSessionRegistry.ATTR_USUARIO_ID, usuarioId);
        attrs.put(DesktopWebSocketSessionRegistry.ATTR_PRINCIPAL, principal);

        lenient().when(session.getId()).thenReturn(id);
        lenient().when(session.getAttributes()).thenReturn(attrs);
        lenient().when(session.isOpen()).thenReturn(true);
        lenient().doAnswer(inv -> {
            TextMessage msg = inv.getArgument(0);
            sentMessages.add(msg.getPayload());
            return null;
        }).when(session).sendMessage(any(TextMessage.class));
        return session;
    }
}
