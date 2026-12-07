package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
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
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Base64;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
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
class PortariaEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private AppPushNotificationUseCase push;

    @Test
    @DisplayName("Correspondência: registra com foto e push, lista, filtra, confirma retirada e exclui")
    void correspondencias() throws Exception {
        ClienteEntity cliente = cliente("corr");
        PedestreEntity ana = pedestre(cliente, "Ana");
        PedestreEntity alheio = pedestre(cliente("outro"), "Alheio");
        em.flush();
        String token = jwtService.generateEstacaoToken(8L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());
        String foto = Base64.getEncoder().encodeToString(new byte[]{1, 2, 3});

        String criada = mockMvc.perform(post("/restful-services/access/correspondencias").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content("{\"destinatarioId\":" + ana.getId() + ",\"tipo\":\"PACOTE\",\"fotoBase64\":\"" + foto + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.destinatarioNome").value("Ana"))
                .andExpect(jsonPath("$.confirmaRetirada").value("N"))
                .andExpect(jsonPath("$.fotoBase64").value(foto))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(criada).get("id").asLong();
        verify(push).enviarParaPedestres(anyList(), eq("Nova encomenda"), eq("Nova correspondência: PACOTE"), anyMap());

        mockMvc.perform(post("/restful-services/access/correspondencias").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content("{\"destinatarioId\":" + alheio.getId() + ",\"tipo\":\"CARTA\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Destinatário não encontrado."));

        mockMvc.perform(get("/restful-services/access/correspondencias").param("client", c).param("retirada", "N")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].fotoBase64").doesNotExist());

        mockMvc.perform(post("/restful-services/access/correspondencias/" + id + "/retirada").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content("{\"nomeQuemRetirou\":\" Bia \",\"documentoQuemRetirou\":\"123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmaRetirada").value("S"))
                .andExpect(jsonPath("$.nomeQuemRetirou").value("Bia"))
                .andExpect(jsonPath("$.fotoBase64").value(foto));

        mockMvc.perform(delete("/restful-services/access/correspondencias/" + id).param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/restful-services/access/correspondencias/" + id).param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Aviso: cria com data e push, edita mantendo a imagem, lista e exclui")
    void avisos() throws Exception {
        ClienteEntity cliente = cliente("aviso");
        em.flush();
        String token = jwtService.generateEstacaoToken(8L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());
        String img = Base64.getEncoder().encodeToString(new byte[]{(byte) 0x89, 'P', 'N', 'G'});

        String criado = mockMvc.perform(post("/restful-services/access/avisos").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content("{\"titulo\":\" Piscina \",\"dataPublicacao\":\"2026-12-10T08:30\",\"imagemBase64\":\"" + img + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("Piscina"))
                .andExpect(jsonPath("$.dataPublicacao").value("2026-12-10T08:30:00"))
                .andReturn().getResponse().getContentAsString();
        JsonNode aviso = objectMapper.readTree(criado);
        long id = aviso.get("id").asLong();
        verify(push).notificarAviso(any(), eq(true));

        mockMvc.perform(post("/restful-services/access/avisos").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content("{\"id\":" + id + ",\"titulo\":\"Piscina fechada\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imagemBase64").value(img));

        mockMvc.perform(get("/restful-services/access/avisos").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].titulo").value("Piscina fechada"))
                .andExpect(jsonPath("$[0].temImagem").value(true));

        mockMvc.perform(delete("/restful-services/access/avisos/" + id).param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/restful-services/access/avisos/" + id).param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    private ClienteEntity cliente(String prefixo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(prefixo);
        c.setNomeUnidadeOrganizacional(prefixo + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private PedestreEntity pedestre(ClienteEntity c, String nome) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setStatus(Status.ATIVO);
        p.setCliente(c);
        em.persist(p);
        return p;
    }
}
