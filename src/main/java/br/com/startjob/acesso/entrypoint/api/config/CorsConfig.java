package br.com.startjob.acesso.entrypoint.api.config;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Configuration
public class CorsConfig {

    /** Desenvolvimento: painel no Vite ou direto no navegador, com ou sem porta explícita. */
    static final List<String> ORIGENS_LOCAIS = List.of(
            "http://localhost", "https://localhost", "http://localhost:*", "https://localhost:*");

    @Bean
    public CorsConfigurationSource corsConfigurationSource(SmartAcessoProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(origensPermitidas(properties));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Requested-With"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    /**
     * Localhost mais o endereço público do painel (WEBSOCKET_ALLOWED_ORIGINS, a mesma lista do WebSocket).
     * Atrás do Nginx o painel chama /api no próprio endereço, mas o backend recebe em HTTP na 8090 e vê a
     * origem https://painel... como outra; sem ela na lista, o login respondia 403 "Invalid CORS request".
     */
    static List<String> origensPermitidas(SmartAcessoProperties properties) {
        List<String> origens = new ArrayList<>(ORIGENS_LOCAIS);
        String lista = properties != null && properties.getWebsocket() != null
                ? properties.getWebsocket().getAllowedOrigins()
                : null;
        if (lista != null && !lista.isBlank()) {
            Arrays.stream(lista.split(","))
                    .map(String::trim)
                    .map(o -> o.endsWith("/") ? o.substring(0, o.length() - 1) : o)
                    .filter(o -> !o.isEmpty())
                    .filter(o -> !origens.contains(o))
                    .forEach(origens::add);
        }
        return origens;
    }
}
