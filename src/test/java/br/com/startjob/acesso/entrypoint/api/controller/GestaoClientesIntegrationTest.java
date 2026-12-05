package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PlanoEntity;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class GestaoClientesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private PasswordHasher passwordHasher;

    private String tokenMestre;
    private String tokenAdminComum;
    private String unidadeNova;

    @BeforeEach
    void dados() {
        ClienteEntity mestre = cliente("Smart Ponto", "smartponto");
        ClienteEntity comum = cliente("Condomínio Comum", "comum-" + System.nanoTime());
        tokenMestre = token(admin(mestre, "admin.mestre"), mestre);
        tokenAdminComum = token(admin(comum, "admin.comum"), comum);
        unidadeNova = "nova" + System.nanoTime();
        em.flush();
    }

    @Test
    @DisplayName("Administrador de condomínio comum não vê nem altera clientes")
    void soUnidadeMestre() throws Exception {
        mockMvc.perform(get("/api/v1/clientes").header("Authorization", "Bearer " + tokenAdminComum))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/clientes").header("Authorization", "Bearer " + tokenAdminComum)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"X\",\"unidade\":\"x\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/clientes").header("Authorization", "Bearer " + tokenMestre))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Cria com plano e administrador (senha do legado), recusa unidade repetida e sem plano, troca planos")
    void criaEAltera() throws Exception {
        String criado = mockMvc.perform(post("/api/v1/clientes").header("Authorization", "Bearer " + tokenMestre)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Residencial Novo","unidade":"%s","email":"contato@novo.com",
                                 "planos":[{"nome":"Mensal","diaVencimento":10,"valor":199.9}],
                                 "loginAdministrador":"admin","senhaAdministrador":"segredo1"}
                                """.formatted(unidadeNova)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAdministrador").value("admin"))
                .andExpect(jsonPath("$.planos[0].nome").value("Mensal"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Integer id = JsonPath.read(criado, "$.id");
        Integer idPlano = JsonPath.read(criado, "$.planos[0].id");

        em.flush();
        UsuarioEntity admin = em.createQuery("select u from UsuarioEntity u where u.cliente.id = :c", UsuarioEntity.class)
                .setParameter("c", id.longValue()).getSingleResult();
        assertThat(admin.getPerfil()).isEqualTo(PerfilAcesso.ADMINISTRADOR);
        assertThat(passwordHasher.matches("segredo1", admin.getSenha())).isTrue();

        mockMvc.perform(post("/api/v1/clientes").header("Authorization", "Bearer " + tokenMestre)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Outro\",\"unidade\":\"%s\",\"planos\":[{\"nome\":\"P\"}],\"loginAdministrador\":\"a\",\"senhaAdministrador\":\"segredo1\"}"
                                .formatted(unidadeNova.toUpperCase())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/clientes").header("Authorization", "Bearer " + tokenMestre)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":%d,\"nome\":\"Residencial Novo\",\"unidade\":\"%s\",\"planos\":[]}".formatted(id, unidadeNova)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/clientes").header("Authorization", "Bearer " + tokenMestre)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":%d,\"nome\":\"Residencial Novo\",\"unidade\":\"%s\",\"planos\":[{\"nome\":\"Anual\"}]}"
                                .formatted(id, unidadeNova)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planos[0].nome").value("Anual"));
        em.flush();
        em.clear();
        assertThat(em.find(PlanoEntity.class, idPlano.longValue()).getRemovido()).isTrue();
        List<UsuarioEntity> admins = em.createQuery("select u from UsuarioEntity u where u.cliente.id = :c", UsuarioEntity.class)
                .setParameter("c", id.longValue()).getResultList();
        assertThat(admins).hasSize(1);

        mockMvc.perform(delete("/api/v1/clientes/" + id).header("Authorization", "Bearer " + tokenMestre))
                .andExpect(status().isNoContent());
        assertThat(em.find(ClienteEntity.class, id.longValue()).getRemovido()).isTrue();
    }

    private ClienteEntity cliente(String nome, String unidade) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(nome);
        c.setNomeUnidadeOrganizacional(unidade);
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private UsuarioEntity admin(ClienteEntity c, String login) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNome(login);
        u.setLogin(login + "." + System.nanoTime());
        u.setSenha("HASH");
        u.setStatus(Status.ATIVO);
        u.setPerfil(PerfilAcesso.ADMINISTRADOR);
        u.setCliente(c);
        em.persist(u);
        return u;
    }

    private String token(UsuarioEntity u, ClienteEntity c) {
        return jwtService.generate(u.getId(), c.getNomeUnidadeOrganizacional(), "ADMINISTRADOR");
    }
}
