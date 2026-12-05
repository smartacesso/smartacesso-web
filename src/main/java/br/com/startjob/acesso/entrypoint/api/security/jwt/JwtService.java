package br.com.startjob.acesso.entrypoint.api.security.jwt;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {

    private final SmartAcessoProperties properties;

    public JwtService(SmartAcessoProperties properties) {
        this.properties = properties;
    }

    public boolean isConfigured() {
        String secret = secret();
        return secret != null && !secret.isBlank();
    }

    public static final String TYPE_APP = "app";
    public static final String TYPE_STATION = "station";
    public static final String TYPE_PEDESTRE = "pedestre";
    private static final java.time.Duration STATION_TOKEN_EXPIRATION = java.time.Duration.ofHours(24);
    /** JwtUtil.STATION_REFRESH_MAX_AGE_MS do legado: o Core renova sem senha até 30 dias após a emissão. */
    private static final java.time.Duration STATION_REFRESH_MAX_AGE = java.time.Duration.ofDays(30);
    /**
     * Audiência do token da web nova. O token do app (morador) também é typ=app, mas o sub dele é o id
     * do pedestre; sem esta marca um token do app passaria como o usuário web de mesmo número.
     */
    public static final String AUDIENCE_WEB = "web";

    /** Token do usuário da web nova (sub = id do usuário). Só ele autentica em /api/**. */
    public String generate(Long userId, String cliente, String perfil) {
        return appToken(userId, cliente, perfil, true);
    }

    /** Token do app mobile (sub = id do pedestre), no formato do JwtUtil.gerarToken do legado. */
    public String generateApp(Long pedestreId, String cliente, String perfil) {
        return appToken(pedestreId, cliente, perfil, false);
    }

    private String appToken(Long subject, String cliente, String perfil, boolean web) {
        Instant now = Instant.now();
        Instant exp = now.plus(properties.getSecurity().getJwt().getExpiration());
        var builder = Jwts.builder()
                .subject(String.valueOf(subject))
                .claim("typ", TYPE_APP)
                .claim("cliente", cliente)
                .claim("perfil", perfil)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp));
        if (web) {
            builder.audience().add(AUDIENCE_WEB);
        }
        return builder.signWith(signingKey()).compact();
    }

    /** Token da estação (JwtUtil.gerarStationToken(estacaoId, clienteId, nome, login) do legado). */
    public String generateEstacaoToken(Long estacaoId, Long clienteId, String nome, String login) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .subject(String.valueOf(estacaoId))
                .claim("typ", TYPE_STATION)
                .claim("clienteId", clienteId)
                .claim("perfil", "ESTACAO")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(STATION_TOKEN_EXPIRATION)))
                .claim("estacaoId", estacaoId);
        if (nome != null) {
            builder.claim("nome", nome);
        }
        if (login != null) {
            builder.claim("login", login);
        }
        return builder.signWith(signingKey()).compact();
    }

    /**
     * Aceita JWT de estação, mesmo expirado, emitido há no máximo 30 dias (JwtUtil.validarTokenParaRefresh
     * do legado). A assinatura é sempre conferida.
     */
    public Claims parseForStationRefresh(String token) {
        Claims claims;
        try {
            claims = parse(token);
        } catch (io.jsonwebtoken.ExpiredJwtException e) {
            claims = e.getClaims();
        }
        if (!TYPE_STATION.equals(claims.get("typ", String.class))) {
            throw new IllegalArgumentException("tipo invalido");
        }
        Date iat = claims.getIssuedAt();
        if (iat == null || iat.toInstant().plus(STATION_REFRESH_MAX_AGE).isBefore(Instant.now())) {
            throw new IllegalArgumentException("token expirado");
        }
        return claims;
    }

    public static boolean isWebToken(Claims claims) {
        return claims != null && TYPE_APP.equals(claims.get("typ", String.class))
                && claims.getAudience() != null && claims.getAudience().contains(AUDIENCE_WEB);
    }

    public String generateStationToken(Long userId, Long clienteId, String perfil) {
        return generateStationToken(userId, clienteId, null, perfil);
    }

    /**
     * Mesmos claims do JwtUtil do legado (sub, typ=station, clienteId, estacaoId, perfil), para que
     * um token emitido por um lado seja aceito pelo outro com o mesmo jwt.secret.
     */
    public String generateStationToken(Long userId, Long clienteId, Long estacaoId, String perfil) {
        Instant now = Instant.now();
        Instant exp = now.plus(STATION_TOKEN_EXPIRATION);
        var builder = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("typ", TYPE_STATION)
                .claim("clienteId", clienteId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp));
        if (estacaoId != null) {
            builder.claim("estacaoId", estacaoId);
        }
        if (perfil != null) {
            builder.claim("perfil", perfil);
        }
        return builder.signWith(signingKey()).compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(signingKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey signingKey() {
        byte[] bytes = requireSecret().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT secret deve ter pelo menos 32 caracteres");
        }
        return Keys.hmacShaKeyFor(bytes);
    }

    private String requireSecret() {
        String secret = secret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT secret não configurado");
        }
        return secret;
    }

    private String secret() {
        if (properties.getSecurity() == null || properties.getSecurity().getJwt() == null) {
            return null;
        }
        return properties.getSecurity().getJwt().getSecret();
    }
}
