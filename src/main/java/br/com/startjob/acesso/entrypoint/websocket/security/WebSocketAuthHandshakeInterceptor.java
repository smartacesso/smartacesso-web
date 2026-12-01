package br.com.startjob.acesso.entrypoint.websocket.security;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.config.SmartAcessoProperties.WebSocketAuthMode;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import br.com.startjob.acesso.entrypoint.api.security.legacy.LegacyDesktopTokenService;
import br.com.startjob.acesso.entrypoint.websocket.session.DesktopWebSocketSessionRegistry;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Autentica o handshake WebSocket das estações desktop em {@code /ws/cadastro/{clienteId}},
 * {@code /ws/local/{clienteId}} e {@code /ws/comando/{clienteId}}.
 * <p>
 * Formas de envio do token aceitas:
 * <ol>
 *     <li>Header {@code Authorization: Bearer <token>} (ou {@code Authorization: <token>})</li>
 *     <li>Header {@code Sec-WebSocket-Protocol} contendo um JWT válido</li>
 *     <li>Query string {@code access_token=<token>} ou {@code token=<token>}</li>
 * </ol>
 * Tipos de token aceitos:
 * <ul>
 *     <li>JWT de estação ({@code typ=station}) com claim {@code clienteId} igual ao do path e {@code sub}/{@code estacaoId} numérico</li>
 *     <li>JWT de usuário web ({@code typ=app} ou sem {@code typ}) cujo usuário ativo no banco pertence ao {@code clienteId} do path</li>
 *     <li>Token desktop legado ({@code timestamp-userId-hashSenha}) validado contra o usuário ativo no banco e seu {@code clienteId}</li>
 * </ul>
 * No modo padrão {@code STRICT}, conexões sem token são recusadas com HTTP 401.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class WebSocketAuthHandshakeInterceptor implements HandshakeInterceptor {

    private static final String HEADER_SEC_WS_PROTOCOL = "Sec-WebSocket-Protocol";

    private final JwtService jwtService;
    private final LegacyDesktopTokenService legacyDesktopTokenService;
    private final UsuarioGateway usuarioGateway;
    private final SmartAcessoProperties properties;

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ) {
        Long pathClienteId = extractPathClienteId(request.getURI());
        if (pathClienteId == null) {
            log.warn("WebSocket recusado: clienteId ausente ou invalido no path uri={}", sanitizeUri(request.getURI()));
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }

        boolean principal = isTruthy(extractQueryParam(request.getURI(), "principal"));
        String token = extractToken(request);

        if (token == null || token.isBlank()) {
            if (isCompatMode()) {
                Long queryUsuarioId = parseLongOrNull(extractQueryParam(request.getURI(), "usuarioId"));
                log.warn("WebSocket aceito em modo COMPAT sem token. clienteId={} usuarioId={} principal={}",
                        pathClienteId, queryUsuarioId, principal);
                attributes.put(DesktopWebSocketSessionRegistry.ATTR_CLIENTE_ID, String.valueOf(pathClienteId));
                if (queryUsuarioId != null) {
                    attributes.put(DesktopWebSocketSessionRegistry.ATTR_USUARIO_ID, queryUsuarioId);
                }
                attributes.put(DesktopWebSocketSessionRegistry.ATTR_PRINCIPAL, principal);
                return true;
            }
            log.warn("WebSocket recusado (401): token ausente. clienteId={}", pathClienteId);
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }

        AuthResult auth = validateToken(token, pathClienteId);
        if (!auth.authorized()) {
            log.warn("WebSocket recusado ({}): {} clienteId={}", auth.status().value(), auth.reason(), pathClienteId);
            response.setStatusCode(auth.status());
            return false;
        }

        attributes.put(DesktopWebSocketSessionRegistry.ATTR_CLIENTE_ID, String.valueOf(pathClienteId));
        if (auth.usuarioId() != null) {
            attributes.put(DesktopWebSocketSessionRegistry.ATTR_USUARIO_ID, auth.usuarioId());
        }
        attributes.put(DesktopWebSocketSessionRegistry.ATTR_PRINCIPAL, principal);
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception
    ) {
        // Nenhuma ação pós-handshake necessária
    }

    private AuthResult validateToken(String token, Long pathClienteId) {
        if (isJwtFormat(token)) {
            return validateJwt(token, pathClienteId);
        }
        return validateLegacyDesktopToken(token, pathClienteId);
    }

    private AuthResult validateJwt(String token, Long pathClienteId) {
        if (!jwtService.isConfigured()) {
            return AuthResult.denied(HttpStatus.UNAUTHORIZED, "JWT nao configurado no servidor");
        }
        final Claims claims;
        try {
            claims = jwtService.parse(token);
        } catch (JwtException | IllegalArgumentException e) {
            return AuthResult.denied(HttpStatus.UNAUTHORIZED, "JWT invalido ou expirado: " + e.getMessage());
        }

        String typ = claims.get("typ", String.class);
        if (JwtService.TYPE_PEDESTRE.equalsIgnoreCase(typ)) {
            return AuthResult.denied(HttpStatus.FORBIDDEN, "Token de pedestre nao pode conectar canal desktop");
        }

        if (JwtService.TYPE_STATION.equalsIgnoreCase(typ)) {
            Long tokenClienteId = extractLongClaim(claims, "clienteId");
            if (tokenClienteId == null) {
                return AuthResult.denied(HttpStatus.UNAUTHORIZED, "clienteId ausente no JWT de estacao");
            }
            if (!pathClienteId.equals(tokenClienteId)) {
                return AuthResult.denied(HttpStatus.FORBIDDEN, "clienteId do token nao confere com o path");
            }
            Long usuarioId = extractLongClaim(claims, "estacaoId");
            if (usuarioId == null) {
                usuarioId = parseLongOrNull(claims.getSubject());
            }
            if (usuarioId == null) {
                return AuthResult.denied(HttpStatus.UNAUTHORIZED, "usuarioId/estacaoId ausente no JWT de estacao");
            }
            return AuthResult.ok(usuarioId);
        }

        // JWT de usuário (typ == app ou legado sem typ): valida usuário ativo e tenant no banco
        Long usuarioId = parseLongOrNull(claims.getSubject());
        if (usuarioId == null) {
            return AuthResult.denied(HttpStatus.UNAUTHORIZED, "Subject invalido no JWT");
        }
        Long claimClienteId = extractLongClaim(claims, "clienteId");
        if (claimClienteId != null && !pathClienteId.equals(claimClienteId)) {
            return AuthResult.denied(HttpStatus.FORBIDDEN, "clienteId do token nao confere com o path");
        }

        Usuario usuario = usuarioGateway.findById(usuarioId).orElse(null);
        if (usuario == null || Boolean.TRUE.equals(usuario.getRemovido()) || usuario.getStatus() != Status.ATIVO) {
            return AuthResult.denied(HttpStatus.UNAUTHORIZED, "Usuario do JWT inexistente ou inativo");
        }
        if (usuario.getCliente() == null || !pathClienteId.equals(usuario.getCliente().getId())) {
            return AuthResult.denied(HttpStatus.FORBIDDEN, "Usuario nao pertence ao clienteId do path");
        }
        return AuthResult.ok(usuario.getId());
    }

    private AuthResult validateLegacyDesktopToken(String token, Long pathClienteId) {
        LegacyDesktopTokenService.ParsedToken parsed = legacyDesktopTokenService.parse(token);
        if (parsed == null) {
            return AuthResult.denied(HttpStatus.UNAUTHORIZED, "Token desktop invalido");
        }
        Usuario usuario = usuarioGateway.findById(parsed.userId()).orElse(null);
        if (usuario == null || Boolean.TRUE.equals(usuario.getRemovido()) || usuario.getStatus() != Status.ATIVO) {
            return AuthResult.denied(HttpStatus.UNAUTHORIZED, "Usuario do token desktop inexistente ou inativo");
        }
        if (!legacyDesktopTokenService.matchesStoredHash(parsed, usuario.getSenha())) {
            return AuthResult.denied(HttpStatus.UNAUTHORIZED, "Credencial do token desktop invalida");
        }
        if (usuario.getCliente() == null || !pathClienteId.equals(usuario.getCliente().getId())) {
            return AuthResult.denied(HttpStatus.FORBIDDEN, "Usuario desktop nao pertence ao clienteId do path");
        }
        return AuthResult.ok(usuario.getId());
    }

    private boolean isCompatMode() {
        return properties != null
                && properties.getWebsocket() != null
                && properties.getWebsocket().getAuthMode() == WebSocketAuthMode.COMPAT;
    }

    private String extractToken(ServerHttpRequest request) {
        HttpHeaders headers = request.getHeaders();
        String authHeader = headers.getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && !authHeader.isBlank()) {
            return stripBearer(authHeader);
        }

        List<String> protocols = headers.get(HEADER_SEC_WS_PROTOCOL);
        if (protocols != null) {
            for (String header : protocols) {
                if (header == null) {
                    continue;
                }
                for (String part : header.split(",")) {
                    String candidate = stripBearer(part.trim());
                    if (isJwtFormat(candidate)) {
                        return candidate;
                    }
                }
            }
        }

        String fromQuery = extractQueryParam(request.getURI(), "access_token");
        if (fromQuery == null || fromQuery.isBlank()) {
            fromQuery = extractQueryParam(request.getURI(), "token");
        }
        return stripBearer(fromQuery);
    }

    static Long extractPathClienteId(URI uri) {
        if (uri == null || uri.getPath() == null) {
            return null;
        }
        String path = uri.getPath();
        while (path.endsWith("/") && path.length() > 1) {
            path = path.substring(0, path.length() - 1);
        }
        int slash = path.lastIndexOf('/');
        if (slash < 0 || slash == path.length() - 1) {
            return null;
        }
        return parseLongOrNull(path.substring(slash + 1));
    }

    static String extractQueryParam(URI uri, String paramName) {
        if (uri == null || paramName == null) {
            return null;
        }
        String rawQuery = uri.getRawQuery();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return null;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
            if (paramName.equals(key)) {
                return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static String stripBearer(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return trimmed.substring(7).trim();
        }
        return trimmed;
    }

    private static boolean isJwtFormat(String token) {
        if (token == null) {
            return false;
        }
        int dots = 0;
        for (int i = 0; i < token.length(); i++) {
            if (token.charAt(i) == '.') {
                dots++;
            }
        }
        return dots == 2;
    }

    private static Long extractLongClaim(Claims claims, String name) {
        Object raw = claims.get(name);
        if (raw instanceof Number n) {
            return n.longValue();
        }
        if (raw instanceof String s) {
            return parseLongOrNull(s);
        }
        return null;
    }

    private static Long parseLongOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isTruthy(String value) {
        if (value == null) {
            return false;
        }
        String trimmed = value.trim();
        return "true".equalsIgnoreCase(trimmed) || "1".equals(trimmed) || "yes".equalsIgnoreCase(trimmed);
    }

    private static String sanitizeUri(URI uri) {
        if (uri == null) {
            return "null";
        }
        return uri.getPath();
    }

    private record AuthResult(boolean authorized, HttpStatus status, Long usuarioId, String reason) {
        static AuthResult ok(Long usuarioId) {
            return new AuthResult(true, HttpStatus.OK, usuarioId, null);
        }

        static AuthResult denied(HttpStatus status, String reason) {
            return new AuthResult(false, status, null, reason);
        }
    }
}
