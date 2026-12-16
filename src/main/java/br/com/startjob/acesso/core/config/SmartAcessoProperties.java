package br.com.startjob.acesso.core.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Getter
@Setter
@ConfigurationProperties(prefix = "smartacesso")
public class SmartAcessoProperties {

    private Security security = new Security();
    private Audit audit = new Audit();
    private Bootstrap bootstrap = new Bootstrap();
    private Totem totem = new Totem();
    private Legado legado = new Legado();
    private WebSocket websocket = new WebSocket();
    private Firebase firebase = new Firebase();
    private AgendamentoLiberacao agendamentoLiberacao = new AgendamentoLiberacao();
    private AlertaPermanencia alertaPermanencia = new AlertaPermanencia();
    private Rhid rhid = new Rhid();
    private TotvsEducacional totvsEducacional = new TotvsEducacional();

    @Getter
    @Setter
    public static class Security {
        private Jwt jwt = new Jwt();
        private RateLimit loginRateLimit = new RateLimit();
        private DesktopApiMode desktopApiMode = DesktopApiMode.REQUIRED;
        private boolean passwordUpgradeOnLogin;
        private boolean includePasswordHashInDesktopLogin;

        @Getter
        @Setter
        public static class Jwt {
            private String secret;
            private Duration expiration;
        }

        @Getter
        @Setter
        public static class RateLimit {
            private int capacity;
            private Duration window;
        }
    }

    public enum DesktopApiMode {
        COMPAT,
        REQUIRED
    }

    @Getter
    @Setter
    public static class Audit {
        private boolean loginEvents;
    }

    @Getter
    @Setter
    public static class Bootstrap {
        private boolean enabled;
        private String unidade;
        private String adminLogin;
        private String adminPassword;
        private String adminNome;
        private String appLogin;
        private String appPassword;
        private String appNome;
    }

    @Getter
    @Setter
    public static class Legado {
        /**
         * Endereço público do painel web (front), terminado em "/" (ex.: https://painel.host/). Os links de
         * cadastro facial apontam para {url}cadastroFacialPorLink.xhtml, que o front atende; o caminho antigo
         * /sistema/cadastroFacialPorLink.xhtml redireciona para cá (links enviados antes da migração).
         */
        private String urlPublica = "http://localhost:5180/";
    }

    @Getter
    @Setter
    public static class Totem {
        private String approvalBaseUrl = "http://localhost:5173";
    }

    @Getter
    @Setter
    public static class WebSocket {
        /**
         * STRICT (padrão): exige JWT válido (estação/usuário) ou token desktop legado válido
         * pertencente ao clienteId do path.
         * COMPAT: permite conexão sem token apenas para transição controlada de clientes
         * legados (se um token for informado, ainda assim é validado rigorosamente).
         */
        private WebSocketAuthMode authMode = WebSocketAuthMode.STRICT;
        private String allowedOrigins = "";
        private int cadastroAckTimeoutSeconds = 15;
        private int comandoTimeoutSeconds = 30;
        private int facialQueueTimeoutSeconds = 90;
        private long facialInitialDelayMs = 400L;
        private long facialRetryBaseDelayMs = 700L;
        private long facialTotemRetryBaseDelayMs = 1500L;
        private long facialFallbackRetryBaseDelayMs = 2000L;
        private int maxTextMessageBufferSize = 10 * 1024 * 1024;
        /**
         * Maior mensagem de texto que a web aceita de uma estação. O Tomcat reserva esse espaço em toda conexão
         * já na abertura (o texto em dobro, por ser char), então não pode ser grande: 1 MB cobre notificação de
         * passagem com foto (~300 KB em base64) sem pesar com dezenas de estações e três canais cada.
         */
        private int maxIncomingMessageBytes = 1024 * 1024;
    }

    public enum WebSocketAuthMode {
        STRICT,
        COMPAT
    }

    @Getter
    @Setter
    public static class Firebase {
        /**
         * Caminho absoluto para o arquivo JSON da service account do Firebase Admin SDK.
         * Também pode ser informado via variável de ambiente FIREBASE_SERVICE_ACCOUNT_PATH
         * ou system property firebase.service.account.path (mesma convenção do legado).
         */
        private String serviceAccountPath;
    }

    @Getter
    @Setter
    public static class AgendamentoLiberacao {
        private boolean enabled = true;
        private long fixedDelayMs = 60_000L;
    }

    /** Desligado enquanto o legado roda a mesma rotina (evita aviso duplicado). */
    @Getter
    @Setter
    public static class AlertaPermanencia {
        private boolean enabled = false;
        private long fixedDelayMs = 60_000L;
    }

    @Getter
    @Setter
    public static class Rhid {
        /** Rotinas automáticas RHID; desligadas enquanto o legado roda as dele. */
        private boolean enabled = false;
    }

    @Getter
    @Setter
    public static class TotvsEducacional {
        /** Token fixo da integração (TOTVS_EDUCACIONAL_TOKEN); sem ele, o endpoint recusa tudo. */
        private String token;
    }
}
