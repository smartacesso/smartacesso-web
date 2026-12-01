package br.com.startjob.acesso.entrypoint.websocket.session;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

/**
 * Registro thread-safe de sessões desktop por unidade ({@code clienteId}).
 * <p>
 * Espelha o comportamento de {@code DesktopWebSocketSessions} do legado:
 * <ul>
 *     <li>Múltiplas estações por {@code clienteId} (fan-out para todas ou direcionado por {@code usuarioId}).</li>
 *     <li>Rastreamento de estação {@code principal} vs secundárias.</li>
 *     <li>Substituição de sessões antigas do mesmo {@code usuarioId} ao reconectar.</li>
 *     <li>Envio thread-safe via {@link ConcurrentWebSocketSessionDecorator}.</li>
 *     <li>Correlação de ACKs por {@code requestId} (comandos) ou por sessão (cadastro).</li>
 * </ul>
 */
@Slf4j
public class DesktopWebSocketSessionRegistry {

    public static final String ATTR_CLIENTE_ID = "sa.clienteId";
    public static final String ATTR_USUARIO_ID = "sa.usuarioId";
    public static final String ATTR_PRINCIPAL = "sa.principal";

    private static final int SEND_TIME_LIMIT_MS = 10_000;

    private final String channelName;
    private final int bufferSizeLimit;
    private final Function<String, Long> estacaoPrincipalResolver;

    private final Map<String, Map<String, WebSocketSession>> sessoesPorUnidade = new ConcurrentHashMap<>();
    /** Espera única por sessão (ACK simples de cadastro sem {@code requestId}). */
    private final Map<String, CompletableFuture<String>> respostasPorSessao = new ConcurrentHashMap<>();
    /** Espera correlacionada por {@code requestId} (múltiplos comandos concorrentes na mesma sessão). */
    private final Map<String, CompletableFuture<String>> respostasPorRequestId = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> requestsPorSessao = new ConcurrentHashMap<>();

    public DesktopWebSocketSessionRegistry(String channelName, int bufferSizeLimit) {
        this(channelName, bufferSizeLimit, clienteId -> null);
    }

    public DesktopWebSocketSessionRegistry(
            String channelName,
            int bufferSizeLimit,
            Function<String, Long> estacaoPrincipalResolver
    ) {
        this.channelName = channelName;
        this.bufferSizeLimit = Math.max(bufferSizeLimit, 1024 * 1024);
        this.estacaoPrincipalResolver = estacaoPrincipalResolver != null ? estacaoPrincipalResolver : id -> null;
    }

    public void onOpen(String clienteId, WebSocketSession rawSession) {
        if (blank(clienteId) || rawSession == null) {
            return;
        }
        WebSocketSession safeSession = wrapSession(rawSession);
        Map<String, WebSocketSession> sessoes = sessoesPorUnidade
                .computeIfAbsent(clienteId, key -> new ConcurrentHashMap<>());
        closeStaleSessionsForSameUsuario(clienteId, sessoes, safeSession);
        sessoes.put(safeSession.getId(), safeSession);
        log.info("WS [{}] aberto clienteId={} usuarioId={} session={} principal={} total={}",
                channelName, clienteId, usuarioIdOf(safeSession), safeSession.getId(),
                isPrincipalSession(safeSession), countOpen(clienteId));
    }

    public void onClose(String clienteId, WebSocketSession session) {
        if (session != null) {
            falharEsperasDaSessao(session.getId(), new TimeoutException("Sessao desktop fechada."));
        }
        if (blank(clienteId) || session == null) {
            return;
        }
        Map<String, WebSocketSession> sessoes = sessoesPorUnidade.get(clienteId);
        if (sessoes != null) {
            sessoes.remove(session.getId());
            if (sessoes.isEmpty()) {
                sessoesPorUnidade.remove(clienteId);
            }
        }
        log.info("WS [{}] fechado clienteId={} session={} total={}",
                channelName, clienteId, session.getId(), countOpen(clienteId));
    }

    public void onMessage(WebSocketSession session, String message) {
        if (session == null || message == null) {
            return;
        }
        String requestId = extrairRequestId(message);
        if (requestId != null) {
            CompletableFuture<String> future = respostasPorRequestId.get(requestId);
            if (future != null && !future.isDone()) {
                future.complete(message);
            }
            return;
        }
        CompletableFuture<String> future = respostasPorSessao.get(session.getId());
        if (future != null && !future.isDone()) {
            future.complete(message);
        }
    }

    public boolean isClienteConectado(String clienteId) {
        return !allOpen(clienteId).isEmpty();
    }

    public boolean isUsuarioConectado(String clienteId, Long usuarioId) {
        return !allOpenForUsuario(clienteId, usuarioId).isEmpty();
    }

    public boolean isPrincipalConectado(String clienteId) {
        return resolvePrincipal(clienteId) != null;
    }

    public boolean isPrincipalUsuario(String clienteId, Long usuarioId) {
        if (usuarioId == null) {
            return false;
        }
        WebSocketSession principal = resolvePrincipal(clienteId);
        return principal != null && usuarioId.equals(usuarioIdOf(principal));
    }

    public int countOpen(String clienteId) {
        return allOpen(clienteId).size();
    }

    public List<Long> usuarioIds(String clienteId) {
        List<Long> ids = new ArrayList<>();
        for (WebSocketSession session : allOpen(clienteId)) {
            Long usuarioId = usuarioIdOf(session);
            if (usuarioId != null && !ids.contains(usuarioId)) {
                ids.add(usuarioId);
            }
        }
        return ids;
    }

    public void broadcast(String clienteId, String json) {
        broadcastExceptSession(clienteId, null, json);
    }

    public void broadcastExceptUsuario(String clienteId, Long exceptUsuarioId, String json) {
        if (exceptUsuarioId == null) {
            broadcast(clienteId, json);
            return;
        }
        List<WebSocketSession> abertas = allOpen(clienteId);
        if (abertas.isEmpty()) {
            log.debug("WS [{}] nenhuma estacao conectada para clienteId={}", channelName, clienteId);
            return;
        }
        int enviadas = 0;
        int ignoradas = 0;
        for (WebSocketSession session : abertas) {
            if (exceptUsuarioId.equals(usuarioIdOf(session))) {
                ignoradas++;
                continue;
            }
            sendText(session, json);
            enviadas++;
        }
        log.info("WS [{}] fan-out clienteId={} enviadas={} abertas={} exceptUsuarioId={} ignoradasOrigem={}",
                channelName, clienteId, enviadas, abertas.size(), exceptUsuarioId, ignoradas);
    }

    public void broadcastExceptSession(String clienteId, WebSocketSession except, String json) {
        List<WebSocketSession> abertas = allOpen(clienteId);
        if (abertas.isEmpty()) {
            log.debug("WS [{}] nenhuma estacao conectada para clienteId={}", channelName, clienteId);
            return;
        }
        String exceptId = except != null ? except.getId() : null;
        int enviadas = 0;
        for (WebSocketSession session : abertas) {
            if (exceptId != null && exceptId.equals(session.getId())) {
                continue;
            }
            sendText(session, json);
            enviadas++;
        }
        log.info("WS [{}] fan-out clienteId={} enviadas={} abertas={}{}",
                channelName, clienteId, enviadas, abertas.size(),
                exceptId != null ? " except=" + exceptId : "");
    }

    public void sendToPrincipal(String clienteId, String json) {
        WebSocketSession destino = resolvePrincipal(clienteId);
        if (destino == null) {
            log.info("WS [{}] nenhuma estacao principal conectada para clienteId={}", channelName, clienteId);
            return;
        }
        sendText(destino, json);
    }

    public void sendToUsuario(String clienteId, Long usuarioId, String json) {
        List<WebSocketSession> abertas = allOpenForUsuario(clienteId, usuarioId);
        if (abertas.isEmpty()) {
            log.info("WS [{}] nenhuma estacao do usuario {} para clienteId={}", channelName, usuarioId, clienteId);
            return;
        }
        for (WebSocketSession session : abertas) {
            sendText(session, json);
        }
    }

    public String broadcastAndWait(String clienteId, String json, int timeoutSegundos) throws Exception {
        List<WebSocketSession> abertas = allOpen(clienteId);
        if (abertas.isEmpty()) {
            throw new TimeoutException("Cliente " + clienteId + " nao esta conectada.");
        }
        WebSocketSession ackSession = resolveAckAlvo(clienteId, abertas);
        Espera espera = registrarEspera(ackSession, json);
        try {
            for (WebSocketSession session : abertas) {
                sendText(session, json);
            }
            return espera.future.get(timeoutSegundos, TimeUnit.SECONDS);
        } finally {
            liberarEspera(ackSession, espera);
        }
    }

    public String sendToPrincipalAndWait(String clienteId, String json, int timeoutSegundos) throws Exception {
        WebSocketSession session = resolvePrincipal(clienteId);
        if (session == null) {
            throw new TimeoutException("Nenhuma estacao principal conectada para clienteId=" + clienteId);
        }
        Espera espera = registrarEspera(session, json);
        try {
            sendText(session, json);
            return espera.future.get(timeoutSegundos, TimeUnit.SECONDS);
        } finally {
            liberarEspera(session, espera);
        }
    }

    public String sendToUsuarioAndWait(String clienteId, Long usuarioId, String json, int timeoutSegundos)
            throws Exception {
        List<WebSocketSession> abertas = allOpenForUsuario(clienteId, usuarioId);
        if (abertas.isEmpty()) {
            throw new TimeoutException("Usuario " + usuarioId + " nao esta conectado no cliente " + clienteId);
        }
        WebSocketSession ackSession = resolveAckSession(abertas);
        Espera espera = registrarEspera(ackSession, json);
        try {
            for (WebSocketSession session : abertas) {
                sendText(session, json);
            }
            return espera.future.get(timeoutSegundos, TimeUnit.SECONDS);
        } finally {
            liberarEspera(ackSession, espera);
        }
    }

    public void clearAll() {
        for (Map<String, WebSocketSession> sessoes : sessoesPorUnidade.values()) {
            for (WebSocketSession session : sessoes.values()) {
                falharEsperasDaSessao(session.getId(), new TimeoutException("Registro de sessoes reiniciado."));
                try {
                    if (session.isOpen()) {
                        session.close(CloseStatus.GOING_AWAY);
                    }
                } catch (Exception ignored) {
                }
            }
        }
        sessoesPorUnidade.clear();
        respostasPorSessao.clear();
        respostasPorRequestId.clear();
        requestsPorSessao.clear();
    }

    WebSocketSession resolvePrincipal(String clienteId) {
        Long designated = estacaoPrincipalResolver.apply(clienteId);
        if (designated != null) {
            WebSocketSession session = sessionDoUsuario(allOpen(clienteId), designated);
            if (session == null) {
                log.info("WS [{}] estacao principal da unidade offline clienteId={} estacaoId={}",
                        channelName, clienteId, designated);
            }
            return session;
        }
        List<WebSocketSession> principais = allPrincipals(clienteId);
        if (principais.size() == 1) {
            return principais.get(0);
        }
        if (principais.size() > 1) {
            log.warn("WS [{}] varias estacoes com principal=true e nenhuma designada. clienteId={}",
                    channelName, clienteId);
        }
        return null;
    }

    private WebSocketSession resolveAckAlvo(String clienteId, List<WebSocketSession> abertas) throws TimeoutException {
        Long designated = estacaoPrincipalResolver.apply(clienteId);
        if (designated != null) {
            WebSocketSession session = sessionDoUsuario(abertas, designated);
            if (session != null) {
                return session;
            }
            log.warn("WS [{}] estacao principal designada offline no fan-out. clienteId={} estacaoId={}",
                    channelName, clienteId, designated);
        } else if (allPrincipals(clienteId).size() > 1) {
            log.warn("WS [{}] fan-out sem principal designada e com varias sessoes principal=true. clienteId={}",
                    channelName, clienteId);
            return abertas.get(0);
        }
        WebSocketSession ackSession = resolveAckSession(abertas);
        if (ackSession == null) {
            throw new TimeoutException("Cliente " + clienteId + " nao esta conectada.");
        }
        return ackSession;
    }

    private WebSocketSession sessionDoUsuario(List<WebSocketSession> sessoes, Long usuarioId) {
        if (usuarioId == null || sessoes == null) {
            return null;
        }
        for (WebSocketSession session : sessoes) {
            if (usuarioId.equals(usuarioIdOf(session))) {
                return session;
            }
        }
        return null;
    }

    private List<WebSocketSession> allPrincipals(String clienteId) {
        List<WebSocketSession> principais = new ArrayList<>();
        for (WebSocketSession session : allOpen(clienteId)) {
            if (isPrincipalSession(session)) {
                principais.add(session);
            }
        }
        return principais;
    }

    List<WebSocketSession> allOpen(String clienteId) {
        if (blank(clienteId)) {
            return List.of();
        }
        Map<String, WebSocketSession> sessoes = sessoesPorUnidade.get(clienteId);
        if (sessoes == null || sessoes.isEmpty()) {
            return List.of();
        }
        List<WebSocketSession> abertas = new ArrayList<>();
        for (WebSocketSession session : sessoes.values()) {
            if (session != null && session.isOpen()) {
                abertas.add(session);
            }
        }
        return abertas;
    }

    private List<WebSocketSession> allOpenForUsuario(String clienteId, Long usuarioId) {
        if (usuarioId == null) {
            return List.of();
        }
        List<WebSocketSession> doUsuario = new ArrayList<>();
        for (WebSocketSession session : allOpen(clienteId)) {
            if (usuarioId.equals(usuarioIdOf(session))) {
                doUsuario.add(session);
            }
        }
        return doUsuario;
    }

    private void closeStaleSessionsForSameUsuario(
            String clienteId,
            Map<String, WebSocketSession> sessoes,
            WebSocketSession nova
    ) {
        Long usuarioId = usuarioIdOf(nova);
        if (usuarioId == null || sessoes == null || sessoes.isEmpty()) {
            return;
        }
        List<WebSocketSession> antigas = new ArrayList<>();
        for (WebSocketSession existente : sessoes.values()) {
            if (existente == null || existente.getId().equals(nova.getId())) {
                continue;
            }
            if (usuarioId.equals(usuarioIdOf(existente))) {
                antigas.add(existente);
            }
        }
        for (WebSocketSession antiga : antigas) {
            sessoes.remove(antiga.getId());
            falharEsperasDaSessao(antiga.getId(), new TimeoutException("Sessao substituida por reconexao."));
            try {
                if (antiga.isOpen()) {
                    antiga.close(CloseStatus.NORMAL.withReason("Substituida por reconexao"));
                }
            } catch (Exception e) {
                log.debug("WS [{}] falha ao fechar sessao antiga {}", channelName, antiga.getId(), e);
            }
            log.info("WS [{}] sessao antiga substituida clienteId={} usuarioId={} oldSession={} newSession={}",
                    channelName, clienteId, usuarioId, antiga.getId(), nova.getId());
        }
    }

    private WebSocketSession wrapSession(WebSocketSession raw) {
        if (raw instanceof ConcurrentWebSocketSessionDecorator) {
            return raw;
        }
        return new ConcurrentWebSocketSessionDecorator(raw, SEND_TIME_LIMIT_MS, bufferSizeLimit);
    }

    private Espera registrarEspera(WebSocketSession session, String json) {
        String requestId = extrairRequestId(json);
        if (requestId == null) {
            CompletableFuture<String> future = new CompletableFuture<>();
            CompletableFuture<String> anterior = respostasPorSessao.put(session.getId(), future);
            if (anterior != null && !anterior.isDone()) {
                anterior.completeExceptionally(new IllegalStateException(
                        "Novo envio iniciado antes de receber resposta do envio anterior."));
            }
            return new Espera(future, null);
        }
        CompletableFuture<String> future = new CompletableFuture<>();
        CompletableFuture<String> anterior = respostasPorRequestId.put(requestId, future);
        if (anterior != null && !anterior.isDone()) {
            anterior.completeExceptionally(new IllegalStateException(
                    "Novo envio iniciado antes de receber resposta do envio anterior."));
        }
        requestsPorSessao.computeIfAbsent(session.getId(), key -> ConcurrentHashMap.newKeySet()).add(requestId);
        return new Espera(future, requestId);
    }

    private void liberarEspera(WebSocketSession session, Espera espera) {
        if (espera == null) {
            return;
        }
        if (espera.requestId != null) {
            boolean removida = respostasPorRequestId.remove(espera.requestId, espera.future);
            if (removida && session != null) {
                Set<String> ids = requestsPorSessao.get(session.getId());
                if (ids != null) {
                    ids.remove(espera.requestId);
                }
            }
            return;
        }
        if (session != null) {
            respostasPorSessao.remove(session.getId(), espera.future);
        }
    }

    private void falharEsperasDaSessao(String sessionId, Exception erro) {
        if (sessionId == null) {
            return;
        }
        CompletableFuture<String> slot = respostasPorSessao.remove(sessionId);
        if (slot != null && !slot.isDone()) {
            slot.completeExceptionally(erro);
        }
        Set<String> ids = requestsPorSessao.remove(sessionId);
        if (ids == null) {
            return;
        }
        for (String requestId : ids) {
            CompletableFuture<String> future = respostasPorRequestId.remove(requestId);
            if (future != null && !future.isDone()) {
                future.completeExceptionally(erro);
            }
        }
    }

    private void sendText(WebSocketSession session, String json) {
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            session.sendMessage(new TextMessage(json));
        } catch (Exception e) {
            log.warn("WS [{}] falha ao enviar mensagem session={} — removendo sessao morta: {}",
                    channelName, session.getId(), e.getMessage());
            removerSessaoMorta(session);
        }
    }

    private void removerSessaoMorta(WebSocketSession session) {
        if (session == null) {
            return;
        }
        try {
            String clienteId = clienteIdOf(session);
            if (clienteId == null) {
                for (Map.Entry<String, Map<String, WebSocketSession>> entry : sessoesPorUnidade.entrySet()) {
                    if (entry.getValue() != null && entry.getValue().containsKey(session.getId())) {
                        clienteId = entry.getKey();
                        break;
                    }
                }
            }
            if (clienteId != null) {
                onClose(clienteId, session);
            }
            if (session.isOpen()) {
                session.close(CloseStatus.SERVER_ERROR);
            }
        } catch (Exception ignored) {
        }
    }

    private WebSocketSession resolveAckSession(List<WebSocketSession> abertas) {
        if (abertas == null || abertas.isEmpty()) {
            return null;
        }
        for (WebSocketSession session : abertas) {
            if (isPrincipalSession(session)) {
                return session;
            }
        }
        return abertas.get(0);
    }

    public static String clienteIdOf(WebSocketSession session) {
        if (session == null) {
            return null;
        }
        Object value = session.getAttributes().get(ATTR_CLIENTE_ID);
        return value != null ? String.valueOf(value) : null;
    }

    public static Long usuarioIdOf(WebSocketSession session) {
        if (session == null) {
            return null;
        }
        Object value = session.getAttributes().get(ATTR_USUARIO_ID);
        if (value instanceof Long l) {
            return l;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value instanceof String s && !s.isBlank()) {
            try {
                return Long.valueOf(s.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static boolean isPrincipalSession(WebSocketSession session) {
        return session != null && Boolean.TRUE.equals(session.getAttributes().get(ATTR_PRINCIPAL));
    }

    /**
     * Lê {@code "requestId":"..."} diretamente do JSON de comando/ACK.
     */
    public static String extrairRequestId(String json) {
        if (json == null) {
            return null;
        }
        String trimmed = json.trim();
        if (trimmed.isEmpty() || trimmed.charAt(0) != '{') {
            return null;
        }
        int key = trimmed.indexOf("\"requestId\"");
        if (key < 0) {
            return null;
        }
        int colon = trimmed.indexOf(':', key + "\"requestId\"".length());
        if (colon < 0) {
            return null;
        }
        int i = colon + 1;
        while (i < trimmed.length() && Character.isWhitespace(trimmed.charAt(i))) {
            i++;
        }
        if (i >= trimmed.length() || trimmed.charAt(i) != '"') {
            return null;
        }
        int end = trimmed.indexOf('"', i + 1);
        if (end < 0) {
            return null;
        }
        String requestId = trimmed.substring(i + 1, end).trim();
        return requestId.isEmpty() ? null : requestId;
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private record Espera(CompletableFuture<String> future, String requestId) {
    }
}
