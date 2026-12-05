package br.com.startjob.acesso.entrypoint.websocket;

import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.ParametroEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.ParametroRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import br.com.startjob.acesso.dataprovider.repository.UsuarioRepository;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import br.com.startjob.acesso.entrypoint.websocket.session.DesktopWebSocketSessionRegistry;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Efeito na estação de uma gravação feita por este backend, igual ao do legado.
 *
 * <p>Durante a convivência as estações podem estar ligadas a qualquer um dos dois lados. O que o
 * Core da estação precisa ver é o mesmo: o aviso em tempo real no canal de cadastro e a
 * DATA_ALTERACAO avançada, que é o cursor do sincronismo periódico (/access/request*).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class EfeitoNaEstacaoIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    private int port;
    @Autowired
    private JwtService jwtService;
    @Autowired
    @Qualifier("cadastroSessionRegistry")
    private DesktopWebSocketSessionRegistry cadastroSessionRegistry;
    @Autowired
    private ClienteRepository clienteRepository;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private ParametroRepository parametroRepository;
    @Autowired
    private PedestreRepository pedestreRepository;

    private ClienteEntity cliente;
    private String jwtWeb;
    private String jwtEstacao;

    @BeforeEach
    void setUp() {
        cadastroSessionRegistry.clearAll();

        cliente = new ClienteEntity();
        cliente.setNome("Condominio Efeito Estacao");
        cliente.setNomeUnidadeOrganizacional("efeito-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        cliente = clienteRepository.save(cliente);

        UsuarioEntity admin = new UsuarioEntity();
        admin.setNome("Admin Efeito");
        admin.setLogin("admin.efeito." + System.nanoTime());
        admin.setSenha("HASH");
        admin.setStatus(Status.ATIVO);
        admin.setPerfil(PerfilAcesso.ADMINISTRADOR);
        admin.setCliente(cliente);
        admin = usuarioRepository.save(admin);

        // Sem facial: o aviso de cadastro não espera confirmação de câmera.
        ParametroEntity envioFacial = new ParametroEntity();
        envioFacial.setCliente(cliente);
        envioFacial.setNome(ParametroCatalogo.ENVIO_FACIAL.getNomePersistido());
        envioFacial.setValor("false");
        parametroRepository.save(envioFacial);

        jwtWeb = jwtService.generate(admin.getId(), cliente.getNomeUnidadeOrganizacional(), admin.getPerfil().name());
        jwtEstacao = jwtService.generateStationToken(301L, cliente.getId(), 301L, "ESTACAO");
    }

    @AfterEach
    void tearDown() {
        cadastroSessionRegistry.clearAll();
        pedestreRepository.deleteAll();
        parametroRepository.deleteAll();
        usuarioRepository.deleteAll();
        clienteRepository.deleteAll();
    }

    @Test
    @DisplayName("Cadastro e exclusão pela web nova chegam na estação na hora e avançam o cursor do sincronismo")
    void cadastroEExclusaoChegamNaEstacao() throws Exception {
        BlockingQueue<String> recebidas = new LinkedBlockingQueue<>();
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.setBearerAuth(jwtEstacao);
        WebSocketSession estacao = new StandardWebSocketClient().execute(
                new TextWebSocketHandler() {
                    @Override
                    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                        recebidas.add(message.getPayload());
                    }
                },
                headers,
                URI.create("ws://localhost:" + port + "/sistema/ws/cadastro/" + cliente.getId() + "?principal=true")
        ).get(5, TimeUnit.SECONDS);

        try {
            LocalDateTime antes = LocalDateTime.now().minusSeconds(1);

            // 1. Cadastro pela API do painel web
            HttpResponse<String> criado = http("POST", "/sistema/api/v1/pedestres",
                    "{\"nome\":\"Pessoa Efeito Estacao\",\"tipo\":\"PEDESTRE\",\"codigoCartaoAcesso\":\"445566\"}");
            assertThat(criado.statusCode()).as("cadastro: %s", criado.body()).isEqualTo(200);
            long id = JSON.readTree(criado.body()).path("id").asLong();

            JsonNode avisoCadastro = aguardarAvisoDoPedestre(recebidas, id);
            assertThat(avisoCadastro.path("name").asText()).isEqualTo("Pessoa Efeito Estacao");
            assertThat(avisoCadastro.path("cardNumber").asText()).isEqualTo("445566");
            assertThat(avisoCadastro.path("removido").asBoolean(false)).isFalse();

            PedestreEntity gravado = pedestreRepository.findById(id).orElseThrow();
            assertThat(gravado.getUniqueId()).as("unique id criado ao gravar").isNotNull();
            assertThat(avisoCadastro.path("uniqueId").asText()).isEqualTo(gravado.getUniqueId().toString());
            assertThat(gravado.getDataAlteracao()).as("cursor do sincronismo").isAfter(antes);
            LocalDateTime alteracaoDoCadastro = gravado.getDataAlteracao();

            Thread.sleep(20);

            // 2. Exclusão pela API do painel web (exclusão lógica, como no legado)
            HttpResponse<String> excluido = http("DELETE", "/sistema/api/v1/pedestres/" + id, null);
            assertThat(excluido.statusCode()).as("exclusão: %s", excluido.body()).isEqualTo(204);

            JsonNode avisoExclusao = aguardarAvisoDoPedestre(recebidas, id);
            assertThat(avisoExclusao.path("removido").asBoolean()).isTrue();
            assertThat(avisoExclusao.path("status").asText()).isEqualTo("INATIVO");
            assertThat(avisoExclusao.path("uniqueId").asText()).isEqualTo(gravado.getUniqueId().toString());

            PedestreEntity removido = pedestreRepository.findById(id).orElseThrow();
            assertThat(removido.getRemovido()).isTrue();
            assertThat(removido.getCodigoCartaoAcesso()).isNull();
            assertThat(removido.getDataAlteracao()).as("cursor avança na exclusão").isAfter(alteracaoDoCadastro);
            assertThat(removido.getUniqueId()).as("unique id não muda").isEqualTo(gravado.getUniqueId());
        } finally {
            estacao.close();
        }
    }

    private JsonNode aguardarAvisoDoPedestre(BlockingQueue<String> recebidas, long id) throws Exception {
        long limite = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < limite) {
            String msg = recebidas.poll(500, TimeUnit.MILLISECONDS);
            if (msg == null) {
                continue;
            }
            JsonNode json = JSON.readTree(msg);
            if (json.path("id").asLong() == id) {
                return json;
            }
        }
        throw new AssertionError("A estação não recebeu aviso do pedestre " + id + " em 10 s");
    }

    private HttpResponse<String> http(String metodo, String caminho, String corpo) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + caminho))
                .header("Authorization", "Bearer " + jwtWeb)
                .header("Content-Type", "application/json");
        builder.method(metodo, corpo == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(corpo));
        return HttpClient.newHttpClient().send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
