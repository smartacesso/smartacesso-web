package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.LocalEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LocalIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSync;

    private ClienteEntity cliente;
    private String tokenAdmin;
    private String tokenPorteiro;

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Condomínio Locais");
        cliente.setNomeUnidadeOrganizacional("locais-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        tokenAdmin = token(usuario("admin", PerfilAcesso.ADMINISTRADOR), "ADMINISTRADOR");
        tokenPorteiro = token(usuario("porteiro", PerfilAcesso.PORTEIRO), "PORTEIRO");
        em.flush();
    }

    @Test
    @DisplayName("Cria com UUID e câmeras, conta as pessoas do local, altera, recusa nome repetido e exclui")
    void cicloCompleto() throws Exception {
        String criado = mockMvc.perform(post("/api/v1/locais").header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"  Bloco A \",\"cameras\":[\"Cam Entrada\",\" \",\"Cam Entrada\",\"Cam Saída\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Bloco A"))
                .andExpect(jsonPath("$.cameras", hasSize(2)))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Integer id = JsonPath.read(criado, "$.id");
        String uuid = JsonPath.read(criado, "$.uuid");
        assertThat(uuid).hasSize(36);

        PedestreEntity p = new PedestreEntity();
        p.setNome("Morador do A");
        p.setTipo(TipoPedestre.PEDESTRE);
        p.setStatus(Status.ATIVO);
        p.setCliente(cliente);
        p.setUuidLocal(uuid);
        em.persist(p);
        em.flush();

        mockMvc.perform(get("/api/v1/locais").header("Authorization", "Bearer " + tokenPorteiro))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/locais").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].pessoas").value(1));

        mockMvc.perform(post("/api/v1/locais").header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":%d,\"nome\":\"Bloco A1\",\"cameras\":[]}".formatted(id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uuid").value(uuid))
                .andExpect(jsonPath("$.cameras", hasSize(0)));
        mockMvc.perform(post("/api/v1/locais").header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"bloco a1\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/v1/locais/" + id).header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isNoContent());
        em.flush();
        em.clear();
        assertThat(em.find(LocalEntity.class, id.longValue()).getRemovido()).isTrue();
        mockMvc.perform(get("/api/v1/locais").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(jsonPath("$", hasSize(0)));
        verify(desktopSync, times(3)).notificarSyncImediato(cliente.getId());
    }

    private UsuarioEntity usuario(String nome, PerfilAcesso perfil) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNome(nome);
        u.setLogin(nome + ".locais." + System.nanoTime());
        u.setSenha("HASH");
        u.setStatus(Status.ATIVO);
        u.setPerfil(perfil);
        u.setCliente(cliente);
        em.persist(u);
        return u;
    }

    private String token(UsuarioEntity u, String perfil) {
        return jwtService.generate(u.getId(), cliente.getNomeUnidadeOrganizacional(), perfil);
    }
}
