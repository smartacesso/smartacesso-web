package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.ConfiguracaoRhidEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.SolicitacaoLiberacaoEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RhidPedestresPedidosEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    @Test
    @DisplayName("RHID: cria, lista sem senha, altera mantendo a senha e não alcança outro cliente")
    void rhid() throws Exception {
        ClienteEntity cliente = cliente("rhid");
        ClienteEntity outro = cliente("rhid-outro");
        ConfiguracaoRhidEntity alheia = new ConfiguracaoRhidEntity();
        alheia.setCliente(outro);
        alheia.setEmail("x@outro.com");
        em.persist(alheia);
        em.flush();
        String token = token(cliente);

        enviar(token, "/rhid", "{\"email\":\" ponto@empresa.com \",\"senha\":\"s1\",\"dominio\":\"emp\","
                + "\"intervaloMinutos\":30,\"exportacaoAutomatica\":true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("OK"));
        enviar(token, "/rhid", "{\"senha\":\"s\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("E-mail é obrigatório."));
        enviar(token, "/rhid", "{\"id\":" + alheia.getId() + ",\"email\":\"a@b.com\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Configuração RHID não encontrada."));

        String lista = mockMvc.perform(get("/restful-services/access/rhid").param("client", id(cliente))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].email").value("ponto@empresa.com"))
                .andExpect(jsonPath("$[0].senha").value(nullValue()))
                .andExpect(jsonPath("$[0].exportacaoAutomatica").value(true))
                .andExpect(jsonPath("$[0].urlBase").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        long idConfig = objectMapper.readTree(lista).get(0).get("id").asLong();

        enviar(token, "/rhid", "{\"id\":" + idConfig + ",\"email\":\"novo@empresa.com\",\"senha\":\"\"}")
                .andExpect(status().isOk());
        em.flush();
        em.clear();
        ConfiguracaoRhidEntity salva = em.find(ConfiguracaoRhidEntity.class, idConfig);
        assertThat(salva.getEmail()).isEqualTo("novo@empresa.com");
        assertThat(salva.getSenha()).isEqualTo("s1");
        assertThat(salva.getExportacaoAutomatica()).isFalse();
        assertThat(salva.getHorasExecucaoAutomatica()).isEqualTo("22");
    }

    @Test
    @DisplayName("Pedestres: planilha, zip de fotos só do cliente e link facial renovado")
    void pedestres() throws Exception {
        ClienteEntity cliente = cliente("ped");
        ClienteEntity outro = cliente("ped-outro");
        PedestreEntity ana = pedestre(cliente, "Ana", TipoPedestre.PEDESTRE);
        ana.setCpf("123");
        ana.setFoto(new byte[]{1, 2, 3});
        ana.setCelular("11999990000");
        PedestreEntity vera = pedestre(cliente, "Vera", TipoPedestre.VISITANTE);
        PedestreEntity alheio = pedestre(outro, "Zeca", TipoPedestre.PEDESTRE);
        alheio.setFoto(new byte[]{9});
        em.flush();
        String token = token(cliente);

        String planilha = enviar(token, "/pedestres/exportar", "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nomeArquivo").value("pedestres.xlsx"))
                .andReturn().getResponse().getContentAsString();
        String aba = entrada(objectMapper.readTree(planilha).get("base64").asString(), "xl/worksheets/sheet1.xml");
        assertThat(aba).contains("Ana").contains("123").doesNotContain("Vera").doesNotContain("Zeca");

        String fotos = enviar(token, "/pedestres/exportar-fotos", "{\"ids\":[" + ana.getId() + "," + vera.getId()
                + "," + alheio.getId() + "]}")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(nomes(objectMapper.readTree(fotos).get("base64").asString()))
                .containsExactly(ana.getId() + "-Ana.jpg");
        enviar(token, "/pedestres/exportar-fotos", "{\"ids\":[" + vera.getId() + "]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Nenhuma foto encontrada."));

        enviar(token, "/pedestres/" + ana.getId() + "/link-facial", "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(containsString("cadastroFacialPorLink.xhtml?cliente="
                        + cliente.getId() + "&idPedestre=" + ana.getId() + "&token=")))
                .andExpect(jsonPath("$.celular").value("11999990000"))
                .andExpect(jsonPath("$.validadeDias").value(1));
        enviar(token, "/pedestres/" + ana.getId() + "/link-facial", "").andExpect(status().isOk());
        assertThat(em.createQuery("select c from CadastroExternoEntity c where c.pedestre.id = :p",
                CadastroExternoEntity.class).setParameter("p", ana.getId()).getResultList()).hasSize(1);
        enviar(token, "/pedestres/" + vera.getId() + "/link-facial", "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Informe o celular ou o e-mail no cadastro para gerar o link."));
        enviar(token, "/pedestres/" + alheio.getId() + "/link-facial", "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Pedestre não encontrado."));
        enviar(token, "/pedestres/" + ana.getId() + "/link-facial/email", "").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Pedidos: exceção pendente, unique id garantido e preenchido, ids inválidos")
    void pedidos() throws Exception {
        ClienteEntity cliente = cliente("pedidos");
        ClienteEntity outro = cliente("pedidos-outro");
        PedestreEntity ana = pedestre(cliente, "Ana", TipoPedestre.PEDESTRE);
        PedestreEntity alheio = pedestre(outro, "Zeca", TipoPedestre.PEDESTRE);
        PedestreEntity semId1 = pedestre(cliente, "Sem 1", TipoPedestre.PEDESTRE);
        PedestreEntity semId2 = pedestre(cliente, "Sem 2", TipoPedestre.PEDESTRE);
        em.flush();
        em.createNativeQuery("update TB_PEDESTRE set UNIQUE_ID = null where ID_PEDESTRE = :a")
                .setParameter("a", semId1.getId()).executeUpdate();
        em.createNativeQuery("update TB_PEDESTRE set UNIQUE_ID = '' where ID_PEDESTRE = :a")
                .setParameter("a", semId2.getId()).executeUpdate();
        em.clear();
        String token = token(cliente);

        String r = enviar(token, "/solicitarExcecao", "{\"idPedestre\":" + alheio.getId()
                + ",\"equipamento\":\"Catraca 1\",\"motivo\":\" Esqueceu o cartão \",\"cartao\":\"777\"}")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        SolicitacaoLiberacaoEntity pedido = em.find(SolicitacaoLiberacaoEntity.class,
                objectMapper.readTree(r).get("id").asLong());
        assertThat(pedido.getStatus()).isEqualTo("PENDENTE");
        assertThat(pedido.getMotivo()).isEqualTo("Esqueceu o cartão");
        assertThat(pedido.getPedestre()).isNull();
        assertThat(pedido.getCliente().getId()).isEqualTo(cliente.getId());
        enviar(token, "/solicitarExcecao", "{\"motivo\":\" \"}").andExpect(status().isBadRequest());

        enviar(token, "/garantirUniqueId", "{\"idUser\":" + ana.getId() + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uniqueId").value(ana.getUniqueId().toString()));
        enviar(token, "/garantirUniqueId", "{\"idUser\":" + alheio.getId() + "}").andExpect(status().isNotFound());
        enviar(token, "/garantirUniqueId", "{\"idUser\":1700000000000}").andExpect(status().isBadRequest());

        enviar(token, "/preencherUniqueIds", "{\"avisar\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atualizados").value(2));
        verify(desktopSyncGateway).notificarSyncImediato(cliente.getId());
        em.clear();
        assertThat(em.find(PedestreEntity.class, semId1.getId()).getUniqueId()).isNotNull();
        assertThat(em.find(PedestreEntity.class, semId2.getId()).getUniqueId()).isNotNull();
        enviar(token, "/preencherUniqueIds", "{}").andExpect(jsonPath("$.atualizados").value(0));
    }

    private ResultActions enviar(String token, String caminho, String corpo) throws Exception {
        return mockMvc.perform(post("/restful-services/access" + caminho).contentType(MediaType.APPLICATION_JSON)
                .content(corpo).header("Authorization", "Bearer " + token));
    }

    private String token(ClienteEntity c) {
        return jwtService.generateEstacaoToken(9L, c.getId(), "Portaria", "portaria");
    }

    private static String id(ClienteEntity c) {
        return String.valueOf(c.getId());
    }

    private ClienteEntity cliente(String nome) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(nome);
        c.setNomeUnidadeOrganizacional(nome + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private PedestreEntity pedestre(ClienteEntity c, String nome, TipoPedestre tipo) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setStatus(Status.ATIVO);
        p.setTipo(tipo);
        p.setCliente(c);
        em.persist(p);
        return p;
    }

    private static String entrada(String base64, String nome) throws Exception {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(base64)))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                if (nome.equals(e.getName())) {
                    return new String(zip.readAllBytes());
                }
            }
        }
        return "";
    }

    private static List<String> nomes(String base64) throws Exception {
        List<String> r = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(base64)))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                r.add(e.getName());
            }
        }
        return r;
    }
}
