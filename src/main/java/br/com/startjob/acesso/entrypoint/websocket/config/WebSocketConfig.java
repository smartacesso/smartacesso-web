package br.com.startjob.acesso.entrypoint.websocket.config;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.entrypoint.websocket.handler.CadastroWebSocketHandler;
import br.com.startjob.acesso.entrypoint.websocket.handler.ComandoWebSocketHandler;
import br.com.startjob.acesso.entrypoint.websocket.handler.LiberacaoWebSocketHandler;
import br.com.startjob.acesso.entrypoint.websocket.security.WebSocketAuthHandshakeInterceptor;
import br.com.startjob.acesso.entrypoint.websocket.session.DesktopWebSocketSessionRegistry;
import jakarta.websocket.server.ServerContainer;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import java.util.Arrays;

/**
 * Configura os endpoints WebSocket para sincronização em tempo real com as estações desktop.
 * <p>
 * Com {@code server.servlet.context-path=/sistema}, os caminhos finais expostos são:
 * <ul>
 *     <li>{@code /sistema/ws/cadastro/{clienteId}} (canal principal de cadastro)</li>
 *     <li>{@code /sistema/ws/local/{clienteId}} (alias legado utilizado pelo Desktop Core e Swing)</li>
 *     <li>{@code /sistema/ws/comando/{clienteId}} (canal de comandos operacionais e ACKs)</li>
 *     <li>{@code /sistema/ws/liberacao/{clienteId}} (liberação Hikvision e inventário de câmeras)</li>
 * </ul>
 */
@lombok.extern.slf4j.Slf4j
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final CadastroWebSocketHandler cadastroWebSocketHandler;
    private final ComandoWebSocketHandler comandoWebSocketHandler;
    private final LiberacaoWebSocketHandler liberacaoWebSocketHandler;
    private final WebSocketAuthHandshakeInterceptor handshakeInterceptor;
    private final SmartAcessoProperties properties;

    public WebSocketConfig(
            @Lazy CadastroWebSocketHandler cadastroWebSocketHandler,
            @Lazy ComandoWebSocketHandler comandoWebSocketHandler,
            @Lazy LiberacaoWebSocketHandler liberacaoWebSocketHandler,
            WebSocketAuthHandshakeInterceptor handshakeInterceptor,
            SmartAcessoProperties properties
    ) {
        this.cadastroWebSocketHandler = cadastroWebSocketHandler;
        this.comandoWebSocketHandler = comandoWebSocketHandler;
        this.liberacaoWebSocketHandler = liberacaoWebSocketHandler;
        this.handshakeInterceptor = handshakeInterceptor;
        this.properties = properties;
    }

    @Bean(name = "cadastroSessionRegistry")
    public DesktopWebSocketSessionRegistry cadastroSessionRegistry() {
        return new DesktopWebSocketSessionRegistry("cadastro", bufferSize());
    }

    @Bean(name = "comandoSessionRegistry")
    public DesktopWebSocketSessionRegistry comandoSessionRegistry() {
        return new DesktopWebSocketSessionRegistry("comando", bufferSize());
    }

    @Bean(name = "liberacaoSessionRegistry")
    public DesktopWebSocketSessionRegistry liberacaoSessionRegistry() {
        return new DesktopWebSocketSessionRegistry("liberacao", bufferSize());
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        String[] allowedOriginPatterns = resolveAllowedOrigins();

        registry.addHandler(cadastroWebSocketHandler, "/ws/cadastro/{clienteId}", "/ws/local/{clienteId}")
                .addInterceptors(handshakeInterceptor)
                .setAllowedOriginPatterns(allowedOriginPatterns);

        registry.addHandler(comandoWebSocketHandler, "/ws/comando/{clienteId}")
                .addInterceptors(handshakeInterceptor)
                .setAllowedOriginPatterns(allowedOriginPatterns);

        registry.addHandler(liberacaoWebSocketHandler, "/ws/liberacao/{clienteId}")
                .addInterceptors(handshakeInterceptor)
                .setAllowedOriginPatterns(allowedOriginPatterns);
    }

    /**
     * Ajusta o maior texto que o container Jakarta WebSocket (Tomcat) aceita das estações
     * (notificação de passagem com foto em base64).
     * Só aplica quando o {@link ServerContainer} está presente (evita erro em testes MockMvc).
     */
    @Bean
    public ServletContextInitializer webSocketContainerBufferInitializer() {
        int maxRecebida = maxMensagemRecebida();
        // O ServletContextInitializer roda antes do WsSci do Tomcat criar o ServerContainer: o atributo ainda não
        // existia, o limite não era aplicado e valia o padrão de 8 KB. ACCESS_NOTIFICATION com foto passava disso e
        // a web fechava o canal da estação com 1009. O listener roda depois de todos os inicializadores.
        return servletContext -> servletContext.addListener(new jakarta.servlet.ServletContextListener() {
            @Override
            public void contextInitialized(jakarta.servlet.ServletContextEvent event) {
                Object attr = event.getServletContext().getAttribute("jakarta.websocket.server.ServerContainer");
                if (attr instanceof ServerContainer container) {
                    // Só o texto: as estações não mandam binário, e o Tomcat reserva os dois buffers por conexão.
                    container.setDefaultMaxTextMessageBufferSize(maxRecebida);
                    log.info("WebSocket: limite de mensagem recebida {} bytes", maxRecebida);
                } else {
                    log.warn("WebSocket: ServerContainer ausente; o limite de mensagem ficou no padrão (8 KB)");
                }
            }
        });
    }

    private int maxMensagemRecebida() {
        if (properties != null && properties.getWebsocket() != null
                && properties.getWebsocket().getMaxIncomingMessageBytes() > 0) {
            return properties.getWebsocket().getMaxIncomingMessageBytes();
        }
        return 1024 * 1024;
    }

    private int bufferSize() {
        if (properties != null && properties.getWebsocket() != null
                && properties.getWebsocket().getMaxTextMessageBufferSize() > 0) {
            return properties.getWebsocket().getMaxTextMessageBufferSize();
        }
        return 10 * 1024 * 1024;
    }

    private String[] resolveAllowedOrigins() {
        String raw = properties != null && properties.getWebsocket() != null
                ? properties.getWebsocket().getAllowedOrigins()
                : "";
        if (raw == null || raw.isBlank()) {
            // Sem lista: navegador só na mesma origem. Clientes nativos não mandam Origin e passam.
            return new String[0];
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
    }
}
