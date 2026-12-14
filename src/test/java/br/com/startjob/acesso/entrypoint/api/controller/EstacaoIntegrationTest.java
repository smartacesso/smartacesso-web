package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import br.com.startjob.acesso.entrypoint.api.security.password.PasswordHasher;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EstacaoIntegrationTest {

    private static final String SENHA_OK = "Estacao@2026";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private PasswordHasher passwordHasher;

    private ClienteEntity cliente;
    private String token;
    private String loginAdmin;

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Unidade Estações");
        cliente.setNomeUnidadeOrganizacional("est-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        UsuarioEntity admin = new UsuarioEntity();
        admin.setNome("admin");
        loginAdmin = "admin.est." + System.nanoTime();
        admin.setLogin(loginAdmin);
        admin.setSenha("HASH");
        admin.setStatus(Status.ATIVO);
        admin.setPerfil(PerfilAcesso.ADMINISTRADOR);
        admin.setCliente(cliente);
        em.persist(admin);
        em.flush();
        token = jwtService.generate(admin.getId(), cliente.getNomeUnidadeOrganizacional(), "ADMINISTRADOR");
    }

    @Test
    @DisplayName("Cria com senha do legado e configuração, uma só principal por unidade, senha ISAPI não volta")
    void criaEPrincipal() throws Exception {
        String a = salvar("{\"nome\":\"Portaria\",\"login\":\"portaria01\",\"senha\":\"%s\",\"principalDaUnidade\":true,"
                + "\"principalMode\":\"true\",\"topdataUrl\":\"http://localhost:8080\",\"hikivisionBaseUrl\":\"http://10.0.0.5\","
                + "\"hikivisionUsername\":\"admin\",\"senhaHikivision\":\"isapi-teste\"}");
        Integer idA = JsonPath.read(a, "$.id");
        assertThat((Boolean) JsonPath.read(a, "$.principalDaUnidade")).isTrue();
        assertThat((Boolean) JsonPath.read(a, "$.temSenhaHikivision")).isTrue();
        assertThat(a).doesNotContain("isapi-teste");

        String b = salvar("{\"nome\":\"Recepção\",\"login\":\"recepcao01\",\"senha\":\"%s\",\"principalDaUnidade\":true}");
        Integer idB = JsonPath.read(b, "$.id");

        em.flush();
        em.clear();
        assertThat(em.find(ClienteEntity.class, cliente.getId()).getIdEstacaoPrincipal()).isEqualTo(idB.longValue());
        EstacaoEntity estA = em.find(EstacaoEntity.class, idA.longValue());
        assertThat(PasswordHasher.isPbkdf2(estA.getSenha())).isTrue();
        assertThat(passwordHasher.matches(SENHA_OK, estA.getSenha())).isTrue();
        assertThat(estA.getConfiguracao().getHikivisionPassword()).isEqualTo("isapi-teste");

        mockMvc.perform(get("/api/v1/estacoes").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.login == 'portaria01')].principalDaUnidade").value(false))
                .andExpect(jsonPath("$[?(@.login == 'portaria01')].topdataUrl").value("http://localhost:8080"));

        // Editar sem senha mantém a senha e a senha ISAPI
        salvar("{\"id\":%d,\"nome\":\"Portaria Norte\",\"login\":\"portaria01\",\"principalMode\":\"auto\"}".formatted(idA)
                .replace("%s", ""));
        em.flush();
        em.clear();
        EstacaoEntity depois = em.find(EstacaoEntity.class, idA.longValue());
        assertThat(passwordHasher.matches(SENHA_OK, depois.getSenha())).isTrue();
        assertThat(depois.getConfiguracao().getHikivisionPassword()).isEqualTo("isapi-teste");

        mockMvc.perform(delete("/api/v1/estacoes/" + idB).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        em.flush();
        em.clear();
        assertThat(em.find(ClienteEntity.class, cliente.getId()).getIdEstacaoPrincipal()).isNull();
    }

    @Test
    @DisplayName("Recusa senha fraca, login de usuário web e login repetido")
    void validacoes() throws Exception {
        mockMvc.perform(post("/api/v1/estacoes").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"X\",\"login\":\"x01\",\"senha\":\"fraca123\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/estacoes").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"X\",\"login\":\"%s\",\"senha\":\"%s\"}".formatted(loginAdmin, SENHA_OK)))
                .andExpect(status().isBadRequest());
        salvar("{\"nome\":\"A\",\"login\":\"maq01\",\"senha\":\"%s\"}");
        mockMvc.perform(post("/api/v1/estacoes").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"B\",\"login\":\"MAQ01\",\"senha\":\"%s\"}".formatted(SENHA_OK)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Backup de equipamentos que a estação enviou fica disponível para quem vê estações")
    void backupEquipamentos() throws Exception {
        Integer id = JsonPath.read(salvar("{\"nome\":\"Portaria\",\"login\":\"portaria02\",\"senha\":\"%s\"}"), "$.id");

        // Antes do primeiro envio: lista vazia, sem data.
        mockMvc.perform(get("/api/v1/estacoes/" + id + "/backup-equipamentos").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estacao").value("Portaria"))
                .andExpect(jsonPath("$.quantidade").value(0))
                .andExpect(jsonPath("$.gravadoEm").doesNotExist());

        // O Core envia com o token da estação, como no sincronismo.
        String tokenEstacao = jwtService.generateEstacaoToken(id.longValue(), cliente.getId(), "Portaria", "portaria02");
        String dispositivos = "[{\\\"identifier\\\":\\\"TOPDATA_1\\\",\\\"manufacturer\\\":\\\"TOPDATA\\\","
                + "\\\"name\\\":\\\"Catraca entrada\\\",\\\"location\\\":\\\"Portaria\\\",\\\"innerNumber\\\":1}]";
        mockMvc.perform(post("/restful-services/access/saveBackupByUser").param("idUser", id.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"backupPreferences\":\"\",\"backupDevices\":\"" + dispositivos + "\"}")
                        .header("Authorization", "Bearer " + tokenEstacao))
                .andExpect(status().isOk());
        em.flush();
        em.clear();

        mockMvc.perform(get("/api/v1/estacoes/" + id + "/backup-equipamentos").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidade").value(1))
                .andExpect(jsonPath("$.gravadoEm").exists())
                .andExpect(jsonPath("$.equipamentos[0].identifier").value("TOPDATA_1"))
                .andExpect(jsonPath("$.equipamentos[0].innerNumber").value(1));

        mockMvc.perform(get("/api/v1/estacoes/999999/backup-equipamentos").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    private String salvar(String json) throws Exception {
        return mockMvc.perform(post("/api/v1/estacoes").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.replace("%s", SENHA_OK)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
