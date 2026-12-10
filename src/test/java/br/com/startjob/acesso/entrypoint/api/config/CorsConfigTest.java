package br.com.startjob.acesso.entrypoint.api.config;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.assertj.core.api.Assertions.assertThat;

class CorsConfigTest {

    private CorsConfiguration configuracao(String allowedOrigins) {
        SmartAcessoProperties properties = new SmartAcessoProperties();
        properties.getWebsocket().setAllowedOrigins(allowedOrigins);
        CorsConfigurationSource source = new CorsConfig().corsConfigurationSource(properties);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/login");
        return source.getCorsConfiguration(request);
    }

    @Test
    void painelPublicadoNoEnderecoConfiguradoPodeLogar() {
        CorsConfiguration config = configuracao("https://painel.smartacesso.com.br");

        assertThat(config.checkOrigin("https://painel.smartacesso.com.br")).isEqualTo("https://painel.smartacesso.com.br");
        assertThat(config.checkOrigin("https://outro-site.com")).isNull();
    }

    @Test
    void painelEmPortaHttpsPropriaPodeLogar() {
        CorsConfiguration config = configuracao("https://painel.smartacesso.com.br:8443/");

        assertThat(config.checkOrigin("https://painel.smartacesso.com.br:8443")).isNotNull();
        assertThat(config.checkOrigin("https://painel.smartacesso.com.br")).isNull();
    }

    @Test
    void localhostComESemPortaContinuaLiberado() {
        CorsConfiguration config = configuracao("");

        assertThat(config.checkOrigin("https://localhost")).isNotNull();
        assertThat(config.checkOrigin("http://localhost")).isNotNull();
        assertThat(config.checkOrigin("http://localhost:5180")).isNotNull();
        assertThat(config.checkOrigin("https://painel.smartacesso.com.br")).isNull();
    }

    @Test
    void listaComVariasOrigens() {
        CorsConfiguration config = configuracao("https://a.com.br, https://b.com.br");

        assertThat(config.checkOrigin("https://a.com.br")).isNotNull();
        assertThat(config.checkOrigin("https://b.com.br")).isNotNull();
    }
}
