package br.com.startjob.acesso.entrypoint.api.security;

import br.com.startjob.acesso.core.gateway.ClienteGateway;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Autenticação por JWT, separada por canal:
 * <ul>
 *   <li>/restful-services/access, /facial e /photo: só JWT de estação (typ=station), como o
 *   StationApiAuthFilter do legado, inclusive o access_token na query e a conferência de client,
 *   idCliente, idUser, idUsuario e idEstacao da query com o token;</li>
 *   <li>demais rotas (web nova, /api/**): só o token do usuário web (typ=app com audiência "web").</li>
 * </ul>
 * Um token de estação ou do app mobile nunca vira usuário web: o sub deles é id de estação ou de
 * pedestre, não de usuário.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String PREFIXO = "/restful-services/";
    private static final Set<String> ESTACAO_PUBLICOS = Set.of("access/action", "access/getlastversion", "photo/action");
    private static final String NAO_AUTORIZADO = "{\"erro\":\"nao autorizado\"}";

    /** Rotas do app que não pedem token (login, health e o pedido de acesso). */
    private static final Set<String> APP_PUBLICOS = Set.of("app/login", "app/health", "app/solicitar-login");

    private final JwtService jwtService;
    private final ClienteGateway clienteGateway;

    public JwtAuthenticationFilter(JwtService jwtService, ClienteGateway clienteGateway) {
        this.jwtService = jwtService;
        this.clienteGateway = clienteGateway;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String caminho = caminhoRestful(request);
        if (caminho != null && exigeJwtDeEstacao(caminho)) {
            if (!autenticarEstacao(request, response)) {
                return;
            }
            filterChain.doFilter(request, response);
            return;
        }
        if (caminho != null && exigeTokenDoApp(caminho)) {
            if (!autenticarApp(request, response)) {
                return;
            }
            filterChain.doFilter(request, response);
            return;
        }
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ") && jwtService.isConfigured()) {
            try {
                Claims claims = jwtService.parse(header.substring(7));
                if (JwtService.isWebToken(claims)) {
                    String perfil = claims.get("perfil", String.class);
                    var authorities = perfil == null
                            ? List.<SimpleGrantedAuthority>of()
                            : List.of(new SimpleGrantedAuthority("ROLE_" + perfil));
                    var authentication = new UsernamePasswordAuthenticationToken(claims.getSubject(), null, authorities);
                    authentication.setDetails(claims);
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (JwtException | IllegalArgumentException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean autenticarEstacao(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String raw = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (raw == null || raw.isBlank()) {
            raw = request.getParameter("access_token");
        }
        String token = stripBearer(raw);
        if (token == null || token.isEmpty() || token.chars().filter(c -> c == '.').count() != 2
                || !jwtService.isConfigured()) {
            return negar(response, HttpServletResponse.SC_UNAUTHORIZED, NAO_AUTORIZADO);
        }
        Claims claims;
        try {
            claims = jwtService.parse(token);
        } catch (JwtException | IllegalArgumentException e) {
            return negar(response, HttpServletResponse.SC_UNAUTHORIZED, NAO_AUTORIZADO);
        }
        if (!JwtService.TYPE_STATION.equals(claims.get("typ", String.class))) {
            return negar(response, HttpServletResponse.SC_UNAUTHORIZED, NAO_AUTORIZADO);
        }
        Long clienteId = longClaim(claims, "clienteId");
        Long userId = parseLong(claims.getSubject());
        if (clienteId == null || userId == null) {
            return negar(response, HttpServletResponse.SC_UNAUTHORIZED, NAO_AUTORIZADO);
        }
        Long clientePedido = primeiroLong(request, "client", "idCliente", "id_cliente");
        Long usuarioPedido = primeiroLong(request, "idUser", "idUsuario", "idEstacao");
        if ((clientePedido != null && !clientePedido.equals(clienteId))
                || (usuarioPedido != null && !usuarioPedido.equals(userId))) {
            return negar(response, HttpServletResponse.SC_FORBIDDEN,
                    "{\"erro\":\"cliente ou usuario nao corresponde ao token\"}");
        }
        var principal = new StationPrincipal(clienteId, userId, longClaim(claims, "estacaoId"));
        var authentication = new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_ESTACAO")));
        authentication.setDetails(claims);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        return true;
    }

    /**
     * Token do app mobile (typ=app sem audiência web), como o resolveAuth do AppRequestService do legado: o
     * cliente vem do claim "cliente" (nome da organização). Erros no formato {message, code} do app.
     */
    private boolean autenticarApp(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            return negar(response, HttpServletResponse.SC_UNAUTHORIZED,
                    "{\"message\":\"Token não fornecido\",\"code\":\"TOKEN_MISSING\"}");
        }
        String invalido = "{\"message\":\"Token inválido\",\"code\":\"TOKEN_INVALID\"}";
        if (!jwtService.isConfigured()) {
            return negar(response, HttpServletResponse.SC_UNAUTHORIZED, invalido);
        }
        Claims claims;
        try {
            claims = jwtService.parse(header.substring(7).trim());
        } catch (JwtException | IllegalArgumentException e) {
            return negar(response, HttpServletResponse.SC_UNAUTHORIZED, invalido);
        }
        if (!JwtService.TYPE_APP.equals(claims.get("typ", String.class)) || JwtService.isWebToken(claims)) {
            return negar(response, HttpServletResponse.SC_UNAUTHORIZED, invalido);
        }
        Long pedestreId = parseLong(claims.getSubject());
        String perfil = claims.get("perfil", String.class);
        Long clienteId = clienteGateway.idPorUnidade(claims.get("cliente", String.class)).orElse(null);
        if (pedestreId == null || perfil == null || clienteId == null) {
            return negar(response, HttpServletResponse.SC_UNAUTHORIZED, invalido);
        }
        var principal = new AppPrincipal(pedestreId, clienteId, perfil);
        var authentication = new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_APP")));
        authentication.setDetails(claims);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        return true;
    }

    static boolean exigeTokenDoApp(String caminho) {
        String c = caminho.toLowerCase(Locale.ROOT);
        while (c.endsWith("/")) {
            c = c.substring(0, c.length() - 1);
        }
        return c.startsWith("app/") && !APP_PUBLICOS.contains(c);
    }

    private static boolean negar(HttpServletResponse response, int status, String corpo) throws IOException {
        SecurityContextHolder.clearContext();
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(corpo);
        return false;
    }

    /** Caminho depois de /restful-services/ (sem o context path), ou null fora dele. */
    static String caminhoRestful(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        if (uri == null) {
            return null;
        }
        if (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) {
            uri = uri.substring(ctx.length());
        }
        if (!uri.regionMatches(true, 0, PREFIXO, 0, PREFIXO.length())) {
            return null;
        }
        return uri.substring(PREFIXO.length());
    }

    static boolean exigeJwtDeEstacao(String caminho) {
        String c = caminho.toLowerCase(Locale.ROOT);
        while (c.endsWith("/")) {
            c = c.substring(0, c.length() - 1);
        }
        if (ESTACAO_PUBLICOS.contains(c)) {
            return false;
        }
        return c.startsWith("access/") || c.startsWith("facial/") || c.startsWith("photo/");
    }

    private static String stripBearer(String v) {
        if (v == null) {
            return null;
        }
        String t = v.trim();
        return t.regionMatches(true, 0, "Bearer ", 0, 7) ? t.substring(7).trim() : t;
    }

    private static Long primeiroLong(HttpServletRequest request, String... nomes) {
        for (String nome : nomes) {
            String v = request.getParameter(nome);
            if (v == null) {
                continue;
            }
            Long n = parseLong(v);
            return n == null ? -1L : n;
        }
        return null;
    }

    private static Long longClaim(Claims claims, String nome) {
        Object raw = claims.get(nome);
        if (raw instanceof Number n) {
            return n.longValue();
        }
        return raw instanceof String s ? parseLong(s) : null;
    }

    private static Long parseLong(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
