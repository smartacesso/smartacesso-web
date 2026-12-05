package br.com.startjob.acesso.entrypoint.api.security.jwt;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * O token de estação precisa valer nos dois sistemas enquanto convivem: o legado (JwtUtil, HMAC
 * manual com os bytes UTF-8 do jwt.secret) e este backend (jjwt) usam o mesmo segredo.
 */
class JwtEstacaoCompatibilidadeLegadoTest {

    private static final String SEGREDO = "segredo-de-teste-com-mais-de-32-bytes-ok";
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        SmartAcessoProperties properties = new SmartAcessoProperties();
        properties.getSecurity().getJwt().setSecret(SEGREDO);
        jwtService = new JwtService(properties);
    }

    @Test
    void aceitaTokenDeEstacaoEmitidoComoOLegado() throws Exception {
        long agora = System.currentTimeMillis() / 1000L;
        String payload = "{\"sub\":\"15\",\"typ\":\"station\",\"clienteId\":42,\"estacaoId\":7,"
                + "\"perfil\":\"ADMINISTRADOR\",\"iat\":" + agora + ",\"exp\":" + (agora + 86400) + "}";
        String token = assinarComoLegado("{\"alg\":\"HS256\",\"typ\":\"JWT\"}", payload);

        Claims claims = jwtService.parse(token);

        assertThat(claims.getSubject()).isEqualTo("15");
        assertThat(claims.get("typ")).isEqualTo(JwtService.TYPE_STATION);
        assertThat(((Number) claims.get("clienteId")).longValue()).isEqualTo(42L);
        assertThat(((Number) claims.get("estacaoId")).longValue()).isEqualTo(7L);
    }

    @Test
    void tokenDeEstacaoEmitidoAquiTemOsClaimsEAAssinaturaQueOLegadoConfere() throws Exception {
        String token = jwtService.generateStationToken(15L, 42L, 7L, "ADMINISTRADOR");

        String[] partes = token.split("\\.");
        assertThat(partes).hasSize(3);
        // O legado recalcula o HMAC sobre "header.payload" com os bytes UTF-8 do segredo.
        assertThat(partes[2]).isEqualTo(B64.encodeToString(hmac(partes[0] + "." + partes[1])));

        JsonNode claims = new ObjectMapper().readTree(B64D.decode(partes[1]));
        assertThat(claims.get("sub").asText()).isEqualTo("15");
        assertThat(claims.get("typ").asText()).isEqualTo("station");
        assertThat(claims.get("clienteId").asLong()).isEqualTo(42L);
        assertThat(claims.get("estacaoId").asLong()).isEqualTo(7L);
        assertThat(claims.get("perfil").asText()).isEqualTo("ADMINISTRADOR");
        assertThat(claims.get("exp").isNumber()).isTrue();
        assertThat(claims.get("iat").isNumber()).isTrue();
    }

    private static String assinarComoLegado(String header, String payload) throws Exception {
        String entrada = B64.encodeToString(header.getBytes(StandardCharsets.UTF_8)) + "."
                + B64.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return entrada + "." + B64.encodeToString(hmac(entrada));
    }

    private static byte[] hmac(String entrada) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SEGREDO.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return mac.doFinal(entrada.getBytes(StandardCharsets.US_ASCII));
    }
}
