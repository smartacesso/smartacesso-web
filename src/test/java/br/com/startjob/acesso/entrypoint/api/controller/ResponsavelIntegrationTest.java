package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.ResponsavelEntity;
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
class ResponsavelIntegrationTest {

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

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Escola");
        cliente.setNomeUnidadeOrganizacional("resp-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        UsuarioEntity admin = new UsuarioEntity();
        admin.setNome("admin");
        admin.setLogin("admin.resp." + System.nanoTime());
        admin.setSenha("HASH");
        admin.setStatus(Status.ATIVO);
        admin.setPerfil(PerfilAcesso.ADMINISTRADOR);
        admin.setCliente(cliente);
        em.persist(admin);
        em.flush();
        token = jwtService.generate(admin.getId(), cliente.getNomeUnidadeOrganizacional(), "ADMINISTRADOR");
    }

    @Test
    @DisplayName("Cria com senha no formato do legado e usuário RESPONSAVEL; editar não duplica o usuário")
    void criaEEdita() throws Exception {
        String criado = mockMvc.perform(post("/api/v1/responsaveis").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\" Maria Mãe \",\"cpf\":\"123.456.789-01\",\"login\":\"maria.mae\",\"senha\":\"segredo1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Maria Mãe"))
                .andExpect(jsonPath("$.cpf").value("12345678901"))
                .andExpect(jsonPath("$.temSenha").value(true))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Integer id = JsonPath.read(criado, "$.id");
        em.flush();
        ResponsavelEntity r = em.find(ResponsavelEntity.class, id.longValue());
        assertThat(PasswordHasher.isPbkdf2(r.getPassword())).isTrue();
        assertThat(passwordHasher.matches("segredo1", r.getPassword())).isTrue();

        PedestreEntity filho = new PedestreEntity();
        filho.setNome("Joãozinho");
        filho.setTipo(TipoPedestre.PEDESTRE);
        filho.setStatus(Status.ATIVO);
        filho.setCliente(cliente);
        filho.getResponsaveisEntidade().add(r);
        em.persist(filho);
        em.flush();

        mockMvc.perform(post("/api/v1/responsaveis").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":%d,\"nome\":\"Maria Mãe\",\"login\":\"maria.mae\",\"senha\":\"\"}".formatted(id)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/responsaveis").param("busca", "123.456").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/v1/responsaveis").param("busca", "maria").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].dependentes").value(1));

        em.flush();
        em.clear();
        List<UsuarioEntity> usuarios = em.createQuery("select u from UsuarioEntity u where u.login = 'maria.mae'",
                UsuarioEntity.class).getResultList();
        assertThat(usuarios).hasSize(1);
        assertThat(usuarios.get(0).getPerfil()).isEqualTo(PerfilAcesso.RESPONSAVEL);
        assertThat(passwordHasher.matches("segredo1", usuarios.get(0).getSenha())).isTrue();
        assertThat(passwordHasher.matches("segredo1", em.find(ResponsavelEntity.class, id.longValue()).getPassword())).isTrue();
    }

    @Test
    @DisplayName("Recusa login em uso e login sem senha; excluir limpa login e inativa o usuário web")
    void validacoesEExclusao() throws Exception {
        String criado = mockMvc.perform(post("/api/v1/responsaveis").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Pai\",\"login\":\"pai.app\",\"senha\":\"segredo1\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Integer id = JsonPath.read(criado, "$.id");

        mockMvc.perform(post("/api/v1/responsaveis").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Outro\",\"login\":\"PAI.APP\",\"senha\":\"segredo1\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/responsaveis").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Sem senha\",\"login\":\"sem.senha\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Informe a senha do login."));

        mockMvc.perform(delete("/api/v1/responsaveis/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        em.flush();
        em.clear();
        ResponsavelEntity r = em.find(ResponsavelEntity.class, id.longValue());
        assertThat(r.getRemovido()).isTrue();
        assertThat(r.getLogin()).isNull();
        assertThat(r.getPassword()).isNull();
        UsuarioEntity u = em.createQuery("select u from UsuarioEntity u where u.login = 'pai.app'", UsuarioEntity.class)
                .getSingleResult();
        assertThat(u.getStatus()).isEqualTo(Status.INATIVO);
    }
}
