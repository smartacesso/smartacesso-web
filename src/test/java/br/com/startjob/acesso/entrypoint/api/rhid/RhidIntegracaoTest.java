package br.com.startjob.acesso.entrypoint.api.rhid;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.RhidApiGateway;
import br.com.startjob.acesso.core.gateway.TotvsConsultaGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.ConfiguracaoRhidEntity;
import br.com.startjob.acesso.dataprovider.entity.MapaIdRhidEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RhidIntegracaoTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private RhidApiGateway rhidApi;
    @MockitoBean
    private TotvsConsultaGateway totvs;

    private final RhidFalso rhid = new RhidFalso();
    private ClienteEntity cliente;
    private String token;

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Empresa RH");
        cliente.setNomeUnidadeOrganizacional("rh" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        UsuarioEntity u = new UsuarioEntity();
        u.setNome("admin");
        u.setLogin("admin.rhid." + System.nanoTime());
        u.setSenha("HASH");
        u.setStatus(Status.ATIVO);
        u.setPerfil(PerfilAcesso.ADMINISTRADOR);
        u.setCliente(cliente);
        em.persist(u);
        em.flush();
        token = jwtService.generate(u.getId(), cliente.getNomeUnidadeOrganizacional(), "ADMINISTRADOR");
        when(rhidApi.abrir(anyString(), anyString(), anyString(), anyString())).thenReturn(rhid);
        when(totvs.consultar(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(i -> soap());
    }

    @Test
    @DisplayName("Configuração pela web: cria, valida, esconde senhas, mantém senha vazia e exclui")
    void configuracao() throws Exception {
        String corpo = "{\"email\":\" RH@Empresa.com \",\"senha\":\"s1\",\"dominios\":[\"dom1\"],"
                + "\"urlTotvs\":\"http://totvs/ws\",\"usuarioTotvs\":\"u\",\"senhaTotvs\":\"t1\"}";
        String criado = mockMvc.perform(post("/api/v1/rhid").contentType(MediaType.APPLICATION_JSON).content(corpo)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("rh@empresa.com"))
                .andExpect(jsonPath("$.senha").value(nullValue()))
                .andExpect(jsonPath("$.codSentencaTotvs").value("API.PTO.001"))
                .andExpect(jsonPath("$.semDominioAcao").value("ENVIAR_TODOS"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(criado).get("id").asLong();

        mockMvc.perform(post("/api/v1/rhid").contentType(MediaType.APPLICATION_JSON).content(corpo)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/rhid/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"rh@empresa.com\",\"dominios\":[]}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/rhid/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"rh@empresa.com\",\"dominios\":[\"dom1\",\"dom2\"],"
                                + "\"urlTotvs\":\"http://totvs/ws\",\"usuarioTotvs\":\"u\"}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dominios", org.hamcrest.Matchers.hasSize(2)));
        em.flush();
        em.clear();
        ConfiguracaoRhidEntity salva = em.find(ConfiguracaoRhidEntity.class, id);
        assertThat(salva.getSenha()).isEqualTo("s1");
        assertThat(salva.getSenhaTotvs()).isEqualTo("t1");

        mockMvc.perform(get("/api/v1/rhid").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].dominios", hasItem("dom2")));
        mockMvc.perform(delete("/api/v1/rhid/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/rhid").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(0)));
    }

    @Test
    @DisplayName("Importação: completa cria no RHID e grava o mapa; incremental atualiza preservando o cartão")
    void importacao() throws Exception {
        long id = config(true);
        String r1 = importar(id, "{\"modo\":\"COMPLETA\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCriados").value(1))
                .andExpect(jsonPath("$.totalErros").value(0))
                .andExpect(jsonPath("$.totalPedestresCriados").value(1))
                .andReturn().getResponse().getContentAsString();
        assertThat(r1).contains("force_ressync_all no domínio dom1: 1/1");
        assertThat(rhid.empresasCriadas).hasSize(1);
        assertThat(rhid.criadas.getFirst().get("cpf")).isEqualTo(12345678901L);
        em.flush();
        em.clear();
        List<MapaIdRhidEntity> mapa = em.createQuery("select m from MapaIdRhidEntity m where m.configuracao.id = :c",
                MapaIdRhidEntity.class).setParameter("c", id).getResultList();
        assertThat(mapa).singleElement().satisfies(m -> {
            assertThat(m.getIdExterno()).isEqualTo("12345678901");
            assertThat(m.getIdRhid()).isEqualTo(500);
        });
        assertThat(em.find(ConfiguracaoRhidEntity.class, id).getUltimaExportacao()).isEqualTo(LocalDate.of(2024, 5, 6));
        PedestreEntity p = em.createQuery("select p from PedestreEntity p where p.cpf = '12345678901' "
                + "and p.cliente.id = :c", PedestreEntity.class).setParameter("c", cliente.getId()).getSingleResult();
        assertThat(p.getCodigoExterno()).isEqualTo("12345678901");
        assertThat(p.getEmpresa().getCnpj()).isEqualTo("11222333000181");

        rhid.pessoas.put(500, new HashMap<>(Map.of("id", 500, "cardCode", 4321, "barcode", "")));
        importar(id, "{\"modo\":\"INCREMENTAL\"}")
                .andExpect(jsonPath("$.totalAtualizados").value(1))
                .andExpect(jsonPath("$.totalCriados").value(0));
        Map<String, Object> put = rhid.atualizadas.getFirst();
        assertThat(put.get("id")).isEqualTo(500);
        assertThat(put.get("cardCode")).isEqualTo(4321);
        assertThat(put).doesNotContainKey("pin");

        importar(id, "{\"modo\":\"PARCIAL\"}").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("AFD: grava o arquivo do domínio e avança a última exportação de AFD")
    void afd() throws Exception {
        long id = config(false);
        Path dir = Files.createTempDirectory("afd-teste");
        em.createQuery("update ConfiguracaoRhidEntity c set c.afdCaminhoDestino = :d where c.id = :id")
                .setParameter("d", dir.toString()).setParameter("id", id).executeUpdate();
        em.clear();
        mockMvc.perform(post("/api/v1/rhid/" + id + "/afd").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inicio\":\"2026-11-01\",\"fim\":\"2026-11-30\"}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalArquivos").value(1))
                .andExpect(jsonPath("$.totalErros").value(0));
        assertThat(Files.readString(dir.resolve("AFD_dom1_20261130.txt"))).isEqualTo("0000000001AFD");
        assertThat(rhid.afdQuery).isEqualTo("afd|20261101|20261130|[1]");
        em.clear();
        assertThat(em.find(ConfiguracaoRhidEntity.class, id).getUltimaExportacaoAfd()).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    private org.springframework.test.web.servlet.ResultActions importar(long id, String corpo) throws Exception {
        return mockMvc.perform(post("/api/v1/rhid/" + id + "/importar").contentType(MediaType.APPLICATION_JSON)
                .content(corpo).header("Authorization", "Bearer " + token));
    }

    private long config(boolean persistir) {
        ConfiguracaoRhidEntity c = new ConfiguracaoRhidEntity();
        c.setCliente(cliente);
        c.setEmail("rh@empresa.com");
        c.setSenha("s1");
        c.setUrlTotvs("http://totvs/ws");
        c.setUsuarioTotvs("u");
        c.setSenhaTotvs("t1");
        c.setPersistirPedestres(persistir);
        br.com.startjob.acesso.dataprovider.entity.DominioRhidEntity d =
                new br.com.startjob.acesso.dataprovider.entity.DominioRhidEntity();
        d.setNomeDominio("dom1");
        d.setConfiguracao(c);
        c.getDominios().add(d);
        em.persist(c);
        em.flush();
        return c.getId();
    }

    private static String soap() {
        String inner = "<NewDataSet><Resultado><CPF>12345678901</CPF><NOME>ANA RH</NOME><MATRICULA>7</MATRICULA>"
                + "<STATUS>1</STATUS><DATAADMISSAO>2020-02-03T00:00:00</DATAADMISSAO>"
                + "<DATAALTERACAO>2024-05-06T10:00:00</DATAALTERACAO><CNPJEMPRESA>11222333000181</CNPJEMPRESA>"
                + "<NOMEHORARIO>Comercial</NOMEHORARIO></Resultado></NewDataSet>";
        return "<Envelope><Body>" + inner.replace("<", "&lt;").replace(">", "&gt;") + "</Body></Envelope>";
    }

    /** RHID em memória: um horário, nenhuma empresa e um equipamento. */
    static class RhidFalso implements RhidApiGateway.Sessao {
        final List<Map<String, Object>> criadas = new ArrayList<>();
        final List<Map<String, Object>> atualizadas = new ArrayList<>();
        final List<Map<String, Object>> empresasCriadas = new ArrayList<>();
        final Map<Integer, Map<String, Object>> pessoas = new HashMap<>();
        String afdQuery;

        @Override
        public RhidApiGateway.Login login() {
            return new RhidApiGateway.Login("tok", null, false);
        }

        @Override
        public RhidApiGateway.Pagina listar(String endpoint, int start, int length, String busca) {
            if (start > 0) {
                return new RhidApiGateway.Pagina(List.of(), 0);
            }
            if (endpoint.contains("shift")) {
                return new RhidApiGateway.Pagina(List.of(Map.of("id", 9, "name", "Comercial")), 1);
            }
            if (endpoint.contains("device")) {
                return new RhidApiGateway.Pagina(List.of(Map.of("id", "77")), 1);
            }
            if (endpoint.contains("company") && !empresasCriadas.isEmpty()) {
                return new RhidApiGateway.Pagina(List.of(Map.of("id", 30, "cnpj", "11222333000181")), 1);
            }
            return new RhidApiGateway.Pagina(List.of(), 0);
        }

        @Override
        public RhidApiGateway.Pagina listarPessoasIndice(int start, int length) {
            return new RhidApiGateway.Pagina(List.of(), 0);
        }

        @Override
        public Map<String, Object> buscarPessoa(int idRhid) {
            return pessoas.getOrDefault(idRhid, Map.of("id", idRhid));
        }

        @Override
        public Integer cadastrarPessoa(Map<String, Object> payload) {
            criadas.add(payload);
            return 500;
        }

        @Override
        public void atualizarPessoa(Map<String, Object> payload) {
            atualizadas.add(payload);
        }

        @Override
        public Integer cadastrarEmpresa(Map<String, Object> payload) {
            empresasCriadas.add(payload);
            return 30;
        }

        @Override
        public void forcarRessincronizacao(int idEquipamento) {
        }

        @Override
        public List<Integer> listarIdsEquipamentos() {
            return List.of(77);
        }

        @Override
        public byte[] baixarAfd(String codigoTipo, String dataIni, String dataFim, String jsonIdsEmpresas,
                                Integer idCompany, Integer idDepartment, Integer idCostCenter, Integer idPerson) {
            afdQuery = codigoTipo + "|" + dataIni + "|" + dataFim + "|" + jsonIdsEmpresas;
            return "0000000001AFD".getBytes();
        }

        @Override
        public void contexto(String contexto) {
        }
    }
}
