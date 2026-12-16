package br.com.startjob.acesso.entrypoint.websocket;

import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.desktop.ComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoSyncDesktop;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.enumeration.TipoResultadoComandoDesktop;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.ParametroEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import br.com.startjob.acesso.dataprovider.repository.ParametroRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import br.com.startjob.acesso.dataprovider.repository.RegraRepository;
import br.com.startjob.acesso.dataprovider.repository.UsuarioRepository;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import br.com.startjob.acesso.entrypoint.api.security.legacy.LegacyDesktopTokenService;
import br.com.startjob.acesso.entrypoint.websocket.session.DesktopWebSocketSessionRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class DesktopWebSocketIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private LegacyDesktopTokenService legacyTokenService;

    @Autowired
    private DesktopSyncGateway desktopSyncGateway;

    @Autowired
    @Qualifier("cadastroSessionRegistry")
    private DesktopWebSocketSessionRegistry cadastroSessionRegistry;

    @Autowired
    @Qualifier("comandoSessionRegistry")
    private DesktopWebSocketSessionRegistry comandoSessionRegistry;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private ParametroRepository parametroRepository;

    @Autowired
    private PedestreRepository pedestreRepository;

    @Autowired
    private RegraRepository regraRepository;

    private ClienteEntity cliente;
    private UsuarioEntity usuario;
    private EmpresaEntity empresaAuto;
    private String stationTokenPrincipal;
    private String stationTokenSecundaria;

    @BeforeEach
    void setUp() {
        cadastroSessionRegistry.clearAll();
        comandoSessionRegistry.clearAll();

        cliente = new ClienteEntity();
        cliente.setNome("Condominio WS Integration");
        cliente.setNomeUnidadeOrganizacional("ws-int-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        cliente = clienteRepository.save(cliente);

        usuario = new UsuarioEntity();
        usuario.setNome("Operador WS");
        usuario.setLogin("op.ws." + System.nanoTime());
        usuario.setSenha("HASH_WS_TESTE");
        usuario.setStatus(Status.ATIVO);
        usuario.setPerfil(PerfilAcesso.ADMINISTRADOR);
        usuario.setCliente(cliente);
        usuario = usuarioRepository.save(usuario);

        empresaAuto = new EmpresaEntity();
        empresaAuto.setNome("Empresa Auto WS");
        empresaAuto.setStatus(Status.ATIVO);
        empresaAuto.setAutoAtendimentoLiberado(true);
        empresaAuto.setCliente(cliente);
        empresaAuto = empresaRepository.save(empresaAuto);

        ParametroEntity envioFacial = new ParametroEntity();
        envioFacial.setCliente(cliente);
        envioFacial.setNome(ParametroCatalogo.ENVIO_FACIAL.getNomePersistido());
        envioFacial.setValor("true");
        parametroRepository.save(envioFacial);

        stationTokenPrincipal = jwtService.generateStationToken(101L, cliente.getId(), "ESTACAO");
        stationTokenSecundaria = jwtService.generateStationToken(102L, cliente.getId(), "ESTACAO");
    }

    @AfterEach
    void tearDown() {
        cadastroSessionRegistry.clearAll();
        comandoSessionRegistry.clearAll();
        pedestreRepository.deleteAll();
        regraRepository.deleteAll();
        parametroRepository.deleteAll();
        empresaRepository.deleteAll();
        usuarioRepository.deleteAll();
        clienteRepository.deleteAll();
    }

    @Test
    @DisplayName("Deve recusar handshake WebSocket sem token ou com clienteId de outro tenant")
    void deveRecusarHandshakeNaoAutorizado() {
        StandardWebSocketClient client = new StandardWebSocketClient();

        // Sem token em /ws/cadastro
        assertThrows(ExecutionException.class, () -> client.execute(
                new RecordingHandler(new LinkedBlockingQueue<>(), null),
                new WebSocketHttpHeaders(),
                URI.create(wsUrl("/ws/cadastro/" + cliente.getId()))
        ).get(5, TimeUnit.SECONDS));

        // Sem token em /ws/comando
        assertThrows(ExecutionException.class, () -> client.execute(
                new RecordingHandler(new LinkedBlockingQueue<>(), null),
                new WebSocketHttpHeaders(),
                URI.create(wsUrl("/ws/comando/" + cliente.getId()))
        ).get(5, TimeUnit.SECONDS));

        // Token válido, mas de outro clienteId
        String outroTenantToken = jwtService.generateStationToken(101L, cliente.getId() + 999L, "ESTACAO");
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.setBearerAuth(outroTenantToken);
        assertThrows(ExecutionException.class, () -> client.execute(
                new RecordingHandler(new LinkedBlockingQueue<>(), null),
                headers,
                URI.create(wsUrl("/ws/cadastro/" + cliente.getId()))
        ).get(5, TimeUnit.SECONDS));

        // Como no legado, só JWT de estação: token desktop antigo (com hash da senha) é recusado...
        String legacyToken = legacyTokenService.issue(usuario.getId(), usuario.getSenha());
        assertThrows(ExecutionException.class, () -> client.execute(
                new RecordingHandler(new LinkedBlockingQueue<>(), null),
                new WebSocketHttpHeaders(),
                URI.create(wsUrl("/ws/local/" + cliente.getId() + "?token=" + legacyToken))
        ).get(5, TimeUnit.SECONDS));

        // ...e JWT de usuário web do mesmo cliente também.
        String webJwt = jwtService.generate(
                usuario.getId(), cliente.getNomeUnidadeOrganizacional(), usuario.getPerfil().name());
        WebSocketHttpHeaders webHeaders = new WebSocketHttpHeaders();
        webHeaders.setBearerAuth(webJwt);
        assertThrows(ExecutionException.class, () -> client.execute(
                new RecordingHandler(new LinkedBlockingQueue<>(), null),
                webHeaders,
                URI.create(wsUrl("/ws/cadastro/" + cliente.getId()))
        ).get(5, TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("Canal /ws/liberacao: conecta com JWT de estacao na query, como o Core, e recusa sem token")
    void deveConectarNoCanalDeLiberacao() throws Exception {
        StandardWebSocketClient client = new StandardWebSocketClient();

        assertThrows(ExecutionException.class, () -> client.execute(
                new RecordingHandler(new LinkedBlockingQueue<>(), null),
                new WebSocketHttpHeaders(),
                URI.create(wsUrl("/ws/liberacao/" + cliente.getId()))
        ).get(5, TimeUnit.SECONDS));

        WebSocketSession ws = client.execute(
                new RecordingHandler(new LinkedBlockingQueue<>(), null),
                new WebSocketHttpHeaders(),
                URI.create(wsUrl("/ws/liberacao/" + cliente.getId() + "?access_token=" + stationTokenSecundaria))
        ).get(5, TimeUnit.SECONDS);
        try {
            assertTrue(ws.isOpen());
        } finally {
            closeQuietly(ws);
        }
    }

    @Test
    @DisplayName("Deve conectar com JWT de estacao (header e query), entregar cadastro fan-out e SYNC_ONE_FACE com ACK")
    void deveEntregarCadastroEFacialComAck() throws Exception {
        StandardWebSocketClient client = new StandardWebSocketClient();
        BlockingQueue<String> cadastroPrincipalMsgs = new LinkedBlockingQueue<>();
        BlockingQueue<String> cadastroSecundariaMsgs = new LinkedBlockingQueue<>();
        BlockingQueue<String> comandoPrincipalMsgs = new LinkedBlockingQueue<>();

        // Principal em /ws/cadastro/{clienteId}?principal=true via Authorization header
        WebSocketHttpHeaders principalHeaders = new WebSocketHttpHeaders();
        principalHeaders.setBearerAuth(stationTokenPrincipal);
        WebSocketSession wsCadPrincipal = client.execute(
                new RecordingHandler(cadastroPrincipalMsgs, null),
                principalHeaders,
                URI.create(wsUrl("/ws/cadastro/" + cliente.getId() + "?principal=true"))
        ).get(5, TimeUnit.SECONDS);

        // Secundária no alias legado /ws/local/{clienteId} com JWT de estação na query (access_token)
        WebSocketSession wsCadSecundaria = client.execute(
                new RecordingHandler(cadastroSecundariaMsgs, null),
                new WebSocketHttpHeaders(),
                URI.create(wsUrl("/ws/local/" + cliente.getId() + "?access_token=" + stationTokenSecundaria))
        ).get(5, TimeUnit.SECONDS);

        // Principal no canal /ws/comando/{clienteId}?principal=true respondendo ACK para SYNC_ONE_FACE
        AtomicInteger syncOneFaceCount = new AtomicInteger();
        WebSocketSession wsCmdPrincipal = client.execute(
                new RecordingHandler(comandoPrincipalMsgs, (session, text) -> {
                    try {
                        JsonNode cmd = objectMapper.readTree(text);
                        if ("SYNC_ONE_FACE".equals(cmd.path("action").asString())) {
                            int attempt = syncOneFaceCount.incrementAndGet();
                            String reqId = cmd.path("requestId").asString();
                            // 1a tentativa simula pedestre ainda não assentou -> testa retry automático!
                            String ack = attempt == 1
                                    ? "{\"requestId\":\"" + reqId + "\",\"action\":\"SYNC_ONE_FACE\",\"ok\":false,\"status\":\"error\",\"message\":\"Pedestre nao encontrado\"}"
                                    : "{\"requestId\":\"" + reqId + "\",\"action\":\"SYNC_ONE_FACE\",\"ok\":true,\"status\":\"ok\",\"message\":\"Face enviada\"}";
                            session.sendMessage(new TextMessage(ack));
                        }
                    } catch (Exception ignored) {
                    }
                }),
                principalHeaders,
                URI.create(wsUrl("/ws/comando/" + cliente.getId() + "?principal=true"))
        ).get(5, TimeUnit.SECONDS);

        try {
            assertTrue(desktopSyncGateway.isClienteConectado(cliente.getId()));
            assertTrue(desktopSyncGateway.isPrincipalConectado(cliente.getId()));

            Pedestre visitante = Pedestre.builder()
                    .id(501L)
                    .nome("Visitante Facial")
                    .cpf("12345678901")
                    .codigoCartaoAcesso("778899")
                    .tipo(TipoPedestre.VISITANTE)
                    .status(Status.ATIVO)
                    .removido(false)
                    .foto(new byte[]{10, 20, 30, 40})
                    .cliente(Cliente.builder().id(cliente.getId()).build())
                    .regras(List.of(PedestreRegra.builder()
                            .id(1L)
                            .regra(Regra.builder().id(2L).tipo(TipoRegra.ACESSO_UNICO).qtdeDeCreditos(1L).build())
                            .qtdeDeCreditos(0L)
                            .qtdeTotalDeCreditos(1L)
                            .removido(false)
                            .build()))
                    .build();

            ResultadoSyncDesktop resultado = desktopSyncGateway.notificarCadastroAguardandoFacial(visitante, true, true);
            assertTrue(resultado.entregue(), "Esperava entrega facial confirmada após retry, detalhe=" + resultado.detalhe());
            assertEquals(2, syncOneFaceCount.get(), "Deve ter feito retry após 'Pedestre nao encontrado'");

            // Ambas as estações receberam o fan-out do cadastro
            String msgPrincipal = cadastroPrincipalMsgs.poll(5, TimeUnit.SECONDS);
            String msgSecundaria = cadastroSecundariaMsgs.poll(5, TimeUnit.SECONDS);
            assertNotNull(msgPrincipal);
            assertNotNull(msgSecundaria);

            JsonNode json = objectMapper.readTree(msgPrincipal);
            assertEquals(501L, json.path("id").asLong());
            assertEquals("Visitante Facial", json.path("name").asString());
            assertEquals("778899", json.path("cardNumber").asString());
            assertFalse(json.path("envioFacial").asBoolean());
            assertTrue(json.path("reenvioFacialObrigatorio").asBoolean());
            assertEquals(Base64.getEncoder().encodeToString(new byte[]{10, 20, 30, 40}),
                    json.path("fotoBase64").asString());
            assertEquals(1L, json.path("pedestreRegras").get(0).path("qtdeDeCreditos").asLong());

            // Verifica que o SYNC_ONE_FACE enviado tinha forcarReenvio=true
            String cmd1 = comandoPrincipalMsgs.poll(5, TimeUnit.SECONDS);
            assertNotNull(cmd1);
            JsonNode cmdJson = objectMapper.readTree(cmd1);
            assertEquals("SYNC_ONE_FACE", cmdJson.path("action").asString());
            assertEquals(501L, cmdJson.path("payload").path("pedestreId").asLong());
            assertTrue(cmdJson.path("payload").path("forcarReenvio").asBoolean());
        } finally {
            closeQuietly(wsCadPrincipal, wsCadSecundaria, wsCmdPrincipal);
        }
    }

    @Test
    @DisplayName("Deve correlacionar comando com ACK, disparar SYNC_IMEDIATO e fazer fan-out de ACCESS_NOTIFICATION")
    void deveExecutarComandosSyncImediatoEFanOutAccessNotification() throws Exception {
        StandardWebSocketClient client = new StandardWebSocketClient();
        BlockingQueue<String> principalMsgs = new LinkedBlockingQueue<>();
        BlockingQueue<String> secundariaMsgs = new LinkedBlockingQueue<>();

        WebSocketHttpHeaders hPrincipal = new WebSocketHttpHeaders();
        hPrincipal.setBearerAuth(stationTokenPrincipal);
        WebSocketSession wsPrincipal = client.execute(
                new RecordingHandler(principalMsgs, (session, text) -> {
                    try {
                        JsonNode cmd = objectMapper.readTree(text);
                        if ("GET_STATUS".equals(cmd.path("action").asString())) {
                            String reqId = cmd.path("requestId").asString();
                            session.sendMessage(new TextMessage(
                                    "{\"requestId\":\"" + reqId + "\",\"action\":\"GET_STATUS\",\"ok\":true,\"status\":\"ok\",\"message\":\"Online\",\"cameraCount\":2}"));
                        }
                    } catch (Exception ignored) {
                    }
                }),
                hPrincipal,
                URI.create(wsUrl("/ws/comando/" + cliente.getId() + "?principal=true"))
        ).get(5, TimeUnit.SECONDS);

        WebSocketHttpHeaders hSecundaria = new WebSocketHttpHeaders();
        hSecundaria.setBearerAuth(stationTokenSecundaria);
        WebSocketSession wsSecundaria = client.execute(
                new RecordingHandler(secundariaMsgs, null),
                hSecundaria,
                URI.create(wsUrl("/ws/comando/" + cliente.getId()))
        ).get(5, TimeUnit.SECONDS);

        try {
            // 1. Comando com ACK correlacionado
            ResultadoComandoDesktop res = desktopSyncGateway.enviarComandoPrincipal(
                    cliente.getId(),
                    ComandoDesktop.builder().action(ComandoDesktop.GET_STATUS).build()
            );
            assertEquals(TipoResultadoComandoDesktop.OK, res.tipo());
            assertEquals("Online", res.detalhe());
            assertNotNull(principalMsgs.poll(3, TimeUnit.SECONDS));

            // 2. Sync imediato chega às duas estações
            desktopSyncGateway.notificarSyncImediato(cliente.getId());
            String syncPrincipal = principalMsgs.poll(5, TimeUnit.SECONDS);
            String syncSecundaria = secundariaMsgs.poll(5, TimeUnit.SECONDS);
            assertNotNull(syncPrincipal);
            assertNotNull(syncSecundaria);
            JsonNode syncNode = objectMapper.readTree(syncPrincipal);
            assertEquals("SYNC_ALL_FROM_WEB", syncNode.path("action").asString());
            assertFalse(syncNode.path("payload").path("full").asBoolean());

            // 3. ACCESS_NOTIFICATION enviada pela secundária é retransmitida à principal sem eco à secundária
            String accessNotif = "{\"action\":\"ACCESS_NOTIFICATION\",\"payload\":{\"name\":\"Carlos\",\"authorized\":true,\"message\":\"ENTRADA LIBERADA\"}}";
            wsSecundaria.sendMessage(new TextMessage(accessNotif));

            String receivedAtPrincipal = principalMsgs.poll(5, TimeUnit.SECONDS);
            assertNotNull(receivedAtPrincipal);
            assertTrue(receivedAtPrincipal.contains("ACCESS_NOTIFICATION"));
            assertNull(secundariaMsgs.poll(300, TimeUnit.MILLISECONDS), "Nao deve haver eco para a estacao de origem");
        } finally {
            closeQuietly(wsPrincipal, wsSecundaria);
        }
    }

    @Test
    @DisplayName("POST /api/v1/totem-visitantes (autoAtendimentoLiberado=true) deve disparar cadastro WS e SYNC_ALL_FROM_WEB apos commit")
    void deveDispararWebSocketAposCadastroAutomaticoNoTotem() throws Exception {
        StandardWebSocketClient client = new StandardWebSocketClient();
        BlockingQueue<String> cadastroMsgs = new LinkedBlockingQueue<>();
        BlockingQueue<String> comandoMsgs = new LinkedBlockingQueue<>();

        WebSocketHttpHeaders hPrincipal = new WebSocketHttpHeaders();
        hPrincipal.setBearerAuth(stationTokenPrincipal);
        WebSocketSession wsCad = client.execute(
                new RecordingHandler(cadastroMsgs, null),
                hPrincipal,
                URI.create(wsUrl("/ws/cadastro/" + cliente.getId() + "?principal=true"))
        ).get(5, TimeUnit.SECONDS);

        WebSocketSession wsCmd = client.execute(
                new RecordingHandler(comandoMsgs, (session, text) -> {
                    try {
                        JsonNode cmd = objectMapper.readTree(text);
                        if ("SYNC_ONE_FACE".equals(cmd.path("action").asString())) {
                            String reqId = cmd.path("requestId").asString();
                            session.sendMessage(new TextMessage(
                                    "{\"requestId\":\"" + reqId + "\",\"action\":\"SYNC_ONE_FACE\",\"ok\":true,\"status\":\"ok\"}"));
                        }
                    } catch (Exception ignored) {
                    }
                }),
                hPrincipal,
                URI.create(wsUrl("/ws/comando/" + cliente.getId() + "?principal=true"))
        ).get(5, TimeUnit.SECONDS);

        try {
            String webJwt = jwtService.generate(
                    usuario.getId(), cliente.getNomeUnidadeOrganizacional(), usuario.getPerfil().name());

            BufferedImage img = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(img, "jpg", bos);
            String fotoBase64 = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bos.toByteArray());

            String body = """
                    {
                        "cpf": "123.456.789-01",
                        "nome": "Visitante Totem Real",
                        "idEmpresa": %d,
                        "observacoes": "Teste E2E WS",
                        "fotoBase64": "%s"
                    }
                    """.formatted(empresaAuto.getId(), fotoBase64);

            HttpClient http = HttpClient.newHttpClient();
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create("http://localhost:" + port + "/sistema/api/v1/totem-visitantes"))
                    .header("Authorization", "Bearer " + webJwt)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> httpResponse = http.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, httpResponse.statusCode(), "Body: " + httpResponse.body());

            // 1. Deve receber o payload do visitante no canal /ws/cadastro/{clienteId}
            String cadastroPayload = cadastroMsgs.poll(5, TimeUnit.SECONDS);
            assertNotNull(cadastroPayload, "Estacao desktop deveria receber cadastro do visitante via WS");
            JsonNode cadJson = objectMapper.readTree(cadastroPayload);
            assertEquals("Visitante Totem Real", cadJson.path("name").asString());
            assertEquals("VISITANTE", cadJson.path("tipo").asString());
            assertTrue(cadJson.path("reenvioFacialObrigatorio").asBoolean());
            assertFalse(cadJson.path("fotoBase64").asString().isBlank());

            // 2. Deve receber SYNC_ALL_FROM_WEB e SYNC_ONE_FACE no canal /ws/comando/{clienteId}
            boolean recebeuSyncAll = false;
            boolean recebeuSyncOneFace = false;
            long deadline = System.currentTimeMillis() + 5_000;
            while (System.currentTimeMillis() < deadline && (!recebeuSyncAll || !recebeuSyncOneFace)) {
                String msg = comandoMsgs.poll(500, TimeUnit.MILLISECONDS);
                if (msg == null) {
                    continue;
                }
                String action = objectMapper.readTree(msg).path("action").asString();
                if ("SYNC_ALL_FROM_WEB".equals(action)) {
                    recebeuSyncAll = true;
                } else if ("SYNC_ONE_FACE".equals(action)) {
                    recebeuSyncOneFace = true;
                }
            }
            assertTrue(recebeuSyncAll, "Deveria receber comando SYNC_ALL_FROM_WEB");
            assertTrue(recebeuSyncOneFace, "Deveria receber comando SYNC_ONE_FACE via fila facial");
        } finally {
            closeQuietly(wsCad, wsCmd);
        }
    }

    @Test
    @DisplayName("ACCESS_NOTIFICATION com foto (~200 KB) passa pelo canal de comando sem derrubar a conexão (1009)")
    void notificacaoComFotoGrandeNaoDerrubaOCanal() throws Exception {
        // O cliente de teste também precisa aceitar mensagem grande (o padrão do Tomcat é 8 KB).
        jakarta.websocket.WebSocketContainer container = jakarta.websocket.ContainerProvider.getWebSocketContainer();
        container.setDefaultMaxTextMessageBufferSize(4 * 1024 * 1024);
        StandardWebSocketClient client = new StandardWebSocketClient(container);
        BlockingQueue<String> principalMsgs = new LinkedBlockingQueue<>();

        WebSocketHttpHeaders hPrincipal = new WebSocketHttpHeaders();
        hPrincipal.setBearerAuth(stationTokenPrincipal);
        WebSocketSession wsPrincipal = client.execute(new RecordingHandler(principalMsgs, null), hPrincipal,
                URI.create(wsUrl("/ws/comando/" + cliente.getId() + "?principal=true"))).get(5, TimeUnit.SECONDS);
        WebSocketHttpHeaders hSecundaria = new WebSocketHttpHeaders();
        hSecundaria.setBearerAuth(stationTokenSecundaria);
        WebSocketSession wsSecundaria = client.execute(new RecordingHandler(new LinkedBlockingQueue<>(), null),
                hSecundaria, URI.create(wsUrl("/ws/comando/" + cliente.getId()))).get(5, TimeUnit.SECONDS);
        try {
            String foto = "A".repeat(200 * 1024);
            wsSecundaria.sendMessage(new TextMessage("{\"action\":\"ACCESS_NOTIFICATION\",\"payload\":{\"name\":\"Gisele\","
                    + "\"authorized\":true,\"message\":\"ENTRADA\",\"base64Image\":\"" + foto + "\"}}"));

            String recebida = principalMsgs.poll(5, TimeUnit.SECONDS);
            assertNotNull(recebida, "A principal não recebeu a notificação com foto");
            assertTrue(recebida.contains(foto));
            assertTrue(wsSecundaria.isOpen(), "A web derrubou o canal da estação que mandou a notificação");
        } finally {
            closeQuietly(wsPrincipal, wsSecundaria);
        }
    }

    private String wsUrl(String pathAndQuery) {
        return "ws://localhost:" + port + "/sistema" + pathAndQuery;
    }

    private void closeQuietly(WebSocketSession... sessions) {
        for (WebSocketSession session : sessions) {
            if (session != null && session.isOpen()) {
                try {
                    session.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static final class RecordingHandler extends TextWebSocketHandler {
        private final BlockingQueue<String> queue;
        private final BiConsumer<WebSocketSession, String> responder;

        private RecordingHandler(BlockingQueue<String> queue, BiConsumer<WebSocketSession, String> responder) {
            this.queue = queue;
            this.responder = responder;
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            queue.offer(message.getPayload());
            if (responder != null) {
                responder.accept(session, message.getPayload());
            }
        }
    }
}
