package br.com.startjob.acesso.contrato;

import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import br.com.startjob.acesso.entrypoint.api.security.password.PasswordHasher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Compara as respostas deste backend com as do legado, descritas em
 * {@code src/test/resources/contratos/legado/*.json} (ver o README da pasta).
 *
 * <p>Falha quando muda o status, falta ou sobra campo, muda o tipo de um campo ou muda um valor
 * fixo. Quem consome esses endpoints (app mobile, Core da estação, Swing) depende exatamente deles.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ContratoLegadoTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ClienteRepository clienteRepository;
    @Autowired
    private PedestreRepository pedestreRepository;
    @Autowired
    private PasswordHasher passwordHasher;

    /** Dados usados pelos arquivos de contrato: unidade "contrato" e morador "morador"/"123456". */
    @BeforeEach
    void dados() {
        ClienteEntity cliente = new ClienteEntity();
        cliente.setNome("Cliente Contrato");
        cliente.setNomeUnidadeOrganizacional("contrato");
        cliente.setStatus(Status.ATIVO);
        cliente = clienteRepository.save(cliente);

        PedestreEntity morador = new PedestreEntity();
        morador.setNome("Morador Contrato");
        morador.setLogin("morador");
        morador.setSenha(passwordHasher.sha256Hex("123456"));
        morador.setStatus(Status.ATIVO);
        morador.setPerfilApp(PerfilAcessoApp.GERENCIAL);
        morador.setCliente(cliente);
        pedestreRepository.save(morador);
    }

    static Stream<String> contratos() throws IOException {
        Resource[] arquivos = new PathMatchingResourcePatternResolver()
                .getResources("classpath:contratos/legado/*.json");
        return Arrays.stream(arquivos)
                .map(Resource::getFilename)
                .sorted(Comparator.naturalOrder());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("contratos")
    void respondeIgualAoLegado(String arquivo) throws Exception {
        JsonNode contrato = ler(arquivo);
        JsonNode req = contrato.get("requisicao");

        MockHttpServletRequestBuilder builder = request(
                org.springframework.http.HttpMethod.valueOf(req.get("metodo").asText()),
                req.get("caminho").asText());
        if (req.hasNonNull("corpo")) {
            builder.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(req.get("corpo")));
        }
        MockHttpServletResponse resposta = mockMvc.perform(builder).andReturn().getResponse();
        String corpo = resposta.getContentAsString(StandardCharsets.UTF_8);

        assertThat(resposta.getStatus())
                .as("%s: status HTTP (corpo: %s)", arquivo, corpo)
                .isEqualTo(contrato.get("status").asInt());

        if (contrato.has("corpoTexto")) {
            assertThat(corpo).as("%s: corpo em texto", arquivo).isEqualTo(contrato.get("corpoTexto").asText());
            return;
        }
        List<String> diferencas = new ArrayList<>();
        comparar(contrato.get("corpo"), JSON.readTree(corpo), "$", diferencas);
        assertThat(diferencas).as("%s: diferenças em relação ao legado. Resposta: %s", arquivo, corpo).isEmpty();
    }

    private static void comparar(JsonNode esperado, JsonNode atual, String caminho, List<String> diferencas) {
        if (esperado.isTextual() && esperado.asText().startsWith("{{")) {
            String tipo = esperado.asText();
            boolean ok = switch (tipo) {
                case "{{string}}" -> atual != null && atual.isTextual() && !atual.asText().isEmpty();
                case "{{number}}" -> atual != null && atual.isNumber();
                case "{{boolean}}" -> atual != null && atual.isBoolean();
                case "{{qualquer}}" -> true;
                default -> false;
            };
            if (!ok) {
                diferencas.add(caminho + ": esperado " + tipo + ", veio " + atual);
            }
            return;
        }
        if (esperado.isObject()) {
            if (atual == null || !atual.isObject()) {
                diferencas.add(caminho + ": esperado objeto, veio " + atual);
                return;
            }
            TreeSet<String> campos = new TreeSet<>();
            esperado.fieldNames().forEachRemaining(campos::add);
            atual.fieldNames().forEachRemaining(campos::add);
            for (String campo : campos) {
                JsonNode e = esperado.get(campo);
                JsonNode a = atual.get(campo);
                boolean eVazio = e == null || e.isNull();
                boolean aVazio = a == null || a.isNull();
                if (eVazio && aVazio) {
                    continue; // null e ausente são equivalentes
                }
                if (e == null) {
                    diferencas.add(caminho + "." + campo + ": campo a mais (o legado não tem)");
                } else if (aVazio && !eVazio) {
                    diferencas.add(caminho + "." + campo + ": campo faltando");
                } else {
                    comparar(e, a, caminho + "." + campo, diferencas);
                }
            }
            return;
        }
        if (esperado.isArray()) {
            if (atual == null || !atual.isArray() || atual.size() != esperado.size()) {
                diferencas.add(caminho + ": esperado lista " + esperado + ", veio " + atual);
                return;
            }
            Iterator<JsonNode> e = esperado.elements();
            Iterator<JsonNode> a = atual.elements();
            int i = 0;
            while (e.hasNext()) {
                comparar(e.next(), a.next(), caminho + "[" + i++ + "]", diferencas);
            }
            return;
        }
        if (!esperado.equals(atual)) {
            diferencas.add(caminho + ": esperado " + esperado + ", veio " + atual);
        }
    }

    private static JsonNode ler(String arquivo) throws IOException {
        try (InputStream in = ContratoLegadoTest.class.getResourceAsStream("/contratos/legado/" + arquivo)) {
            return JSON.readTree(in);
        }
    }
}
