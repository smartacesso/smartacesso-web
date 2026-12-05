package br.com.startjob.acesso.entrypoint.websocket.security;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.config.SmartAcessoProperties.WebSocketAuthMode;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import br.com.startjob.acesso.entrypoint.api.security.legacy.LegacyDesktopTokenService;
import br.com.startjob.acesso.entrypoint.websocket.session.DesktopWebSocketSessionRegistry;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebSocketAuthHandshakeInterceptorTest {

    private static final String SECRET = "test-secret-must-be-at-least-32-chars-for-hs256";

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebSocketHandler wsHandler;

    private SmartAcessoProperties properties;
    private JwtService jwtService;
    private LegacyDesktopTokenService legacyTokenService;
    private WebSocketAuthHandshakeInterceptor interceptor;

    @BeforeEach
    void setUp() {
        properties = new SmartAcessoProperties();
        properties.getSecurity().getJwt().setSecret(SECRET);
        properties.getSecurity().getJwt().setExpiration(Duration.ofHours(8));
        properties.getWebsocket().setAuthMode(WebSocketAuthMode.STRICT);

        jwtService = new JwtService(properties);
        interceptor = new WebSocketAuthHandshakeInterceptor(jwtService, properties);
    }

    @Test
    @DisplayName("STRICT deve recusar handshake sem token com HTTP 401")
    void deveRecusarSemTokenNoModoStrict() {
        ServerHttpRequest request = mockRequest("/sistema/ws/cadastro/10?principal=true", new HttpHeaders());
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        Map<String, Object> attrs = new HashMap<>();

        boolean allowed = interceptor.beforeHandshake(request, response, wsHandler, attrs);

        assertFalse(allowed);
        verify(response).setStatusCode(HttpStatus.UNAUTHORIZED);
        assertTrue(attrs.isEmpty());
    }

    @Test
    @DisplayName("COMPAT deve permitir handshake sem token marcando clienteId e principal")
    void devePermitirSemTokenNoModoCompat() {
        properties.getWebsocket().setAuthMode(WebSocketAuthMode.COMPAT);
        ServerHttpRequest request = mockRequest("/sistema/ws/local/10?principal=true&usuarioId=55", new HttpHeaders());
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        Map<String, Object> attrs = new HashMap<>();

        boolean allowed = interceptor.beforeHandshake(request, response, wsHandler, attrs);

        assertTrue(allowed);
        assertEquals("10", attrs.get(DesktopWebSocketSessionRegistry.ATTR_CLIENTE_ID));
        assertEquals(55L, attrs.get(DesktopWebSocketSessionRegistry.ATTR_USUARIO_ID));
        assertEquals(Boolean.TRUE, attrs.get(DesktopWebSocketSessionRegistry.ATTR_PRINCIPAL));
    }

    @Test
    @DisplayName("Deve aceitar JWT typ=station via header Authorization quando clienteId confere")
    void deveAceitarJwtStationViaHeader() {
        String token = jwtService.generateStationToken(42L, 10L, "ESTACAO");
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        ServerHttpRequest request = mockRequest("/sistema/ws/cadastro/10?principal=true", headers);
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        Map<String, Object> attrs = new HashMap<>();

        boolean allowed = interceptor.beforeHandshake(request, response, wsHandler, attrs);

        assertTrue(allowed);
        assertEquals("10", attrs.get(DesktopWebSocketSessionRegistry.ATTR_CLIENTE_ID));
        assertEquals(42L, attrs.get(DesktopWebSocketSessionRegistry.ATTR_USUARIO_ID));
        assertEquals(Boolean.TRUE, attrs.get(DesktopWebSocketSessionRegistry.ATTR_PRINCIPAL));
    }

    @Test
    @DisplayName("Deve aceitar JWT typ=station via query param access_token e via Sec-WebSocket-Protocol")
    void deveAceitarJwtStationViaQueryESubprotocol() {
        String token = jwtService.generateStationToken(42L, 10L, "ESTACAO");

        ServerHttpRequest reqQuery = mockRequest(
                "/sistema/ws/comando/10?principal=false&access_token=" + token, new HttpHeaders());
        Map<String, Object> attrsQuery = new HashMap<>();
        assertTrue(interceptor.beforeHandshake(reqQuery, mock(ServerHttpResponse.class), wsHandler, attrsQuery));
        assertEquals(42L, attrsQuery.get(DesktopWebSocketSessionRegistry.ATTR_USUARIO_ID));
        assertEquals(Boolean.FALSE, attrsQuery.get(DesktopWebSocketSessionRegistry.ATTR_PRINCIPAL));

        HttpHeaders protoHeaders = new HttpHeaders();
        protoHeaders.add("Sec-WebSocket-Protocol", "bearer, " + token);
        ServerHttpRequest reqProto = mockRequest("/sistema/ws/comando/10", protoHeaders);
        Map<String, Object> attrsProto = new HashMap<>();
        assertTrue(interceptor.beforeHandshake(reqProto, mock(ServerHttpResponse.class), wsHandler, attrsProto));
        assertEquals(42L, attrsProto.get(DesktopWebSocketSessionRegistry.ATTR_USUARIO_ID));
    }

    @Test
    @DisplayName("Deve recusar JWT typ=station de outro clienteId com HTTP 403")
    void deveRecusarJwtStationDeOutroCliente() {
        String token = jwtService.generateStationToken(42L, 99L, "ESTACAO");
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        ServerHttpRequest request = mockRequest("/sistema/ws/cadastro/10", headers);
        ServerHttpResponse response = mock(ServerHttpResponse.class);

        boolean allowed = interceptor.beforeHandshake(request, response, wsHandler, new HashMap<>());

        assertFalse(allowed);
        verify(response).setStatusCode(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("Deve recusar token de pedestre com HTTP 403")
    void deveRecusarTokenDePedestre() {
        String pedestreJwt = Jwts.builder()
                .subject("77")
                .claim("typ", JwtService.TYPE_PEDESTRE)
                .claim("clienteId", 10L)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        ServerHttpRequest request = mockRequest("/sistema/ws/cadastro/10?token=" + pedestreJwt, new HttpHeaders());
        ServerHttpResponse response = mock(ServerHttpResponse.class);

        assertFalse(interceptor.beforeHandshake(request, response, wsHandler, new HashMap<>()));
        verify(response).setStatusCode(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("Como o legado: recusa JWT de usuario web, mesmo do mesmo cliente")
    void deveRecusarJwtDeUsuarioWeb() {
        String token = jwtService.generate(7L, "Condominio", PerfilAcesso.ADMINISTRADOR.name());

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        Map<String, Object> attrs = new HashMap<>();
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        assertFalse(interceptor.beforeHandshake(
                mockRequest("/sistema/ws/cadastro/10", headers), response, wsHandler, attrs));
        verify(response).setStatusCode(HttpStatus.FORBIDDEN);
        assertTrue(attrs.isEmpty());
    }

    @Test
    @DisplayName("Como o legado: recusa token desktop antigo (timestamp-id-hashSenha)")
    void deveRecusarTokenDesktopLegado() {
        String legacyToken = new LegacyDesktopTokenService().issue(9L, "HASH_VALIDO");

        ServerHttpResponse response = mock(ServerHttpResponse.class);
        Map<String, Object> attrs = new HashMap<>();
        assertFalse(interceptor.beforeHandshake(
                mockRequest("/sistema/ws/local/10?token=" + legacyToken, new HttpHeaders()),
                response, wsHandler, attrs));
        verify(response).setStatusCode(HttpStatus.UNAUTHORIZED);
        assertTrue(attrs.isEmpty());
    }

    @Test
    @DisplayName("Deve recusar clienteId invalido no path com HTTP 400")
    void deveRecusarClienteIdInvalido() {
        ServerHttpRequest request = mockRequest("/sistema/ws/cadastro/invalido", new HttpHeaders());
        ServerHttpResponse response = mock(ServerHttpResponse.class);

        assertFalse(interceptor.beforeHandshake(request, response, wsHandler, new HashMap<>()));
        verify(response).setStatusCode(HttpStatus.BAD_REQUEST);
    }

    private ServerHttpRequest mockRequest(String pathAndQuery, HttpHeaders headers) {
        ServerHttpRequest request = mock(ServerHttpRequest.class);
        when(request.getURI()).thenReturn(URI.create("ws://localhost:8080" + pathAndQuery));
        lenient().when(request.getHeaders()).thenReturn(headers);
        return request;
    }
}
