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

    public String generate(Long userId, String cliente, String perfil) {
        Instant now = Instant.now();
        Instant exp = now.plus(properties.getSecurity().getJwt().getExpiration());
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("typ", TYPE_APP)
                .claim("cliente", cliente)
                .claim("perfil", perfil)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(signingKey())
                .compact();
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
