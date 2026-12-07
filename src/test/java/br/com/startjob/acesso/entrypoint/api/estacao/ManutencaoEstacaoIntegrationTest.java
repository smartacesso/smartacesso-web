package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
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

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ManutencaoEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    @Test
    @DisplayName("Alteração em massa: lista com filtro, aplica empresa e sempre liberado, grava justificativa")
    void alteracaoEmMassa() throws Exception {
        ClienteEntity cliente = new ClienteEntity();
        cliente.setNome("massa");
        cliente.setNomeUnidadeOrganizacional("massa" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        EmpresaEntity empresa = new EmpresaEntity();
        empresa.setNome("Apto 3");
        empresa.setStatus(Status.ATIVO);
        empresa.setCliente(cliente);
        em.persist(empresa);
        PedestreEntity ana = pedestre(cliente, "Ana");
        PedestreEntity bruno = pedestre(cliente, "Bruno");
        em.flush();
        String token = jwtService.generateEstacaoToken(8L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());

        mockMvc.perform(get("/restful-services/access/alteracao-massa/pedestres").param("client", c).param("nome", "an")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nome").value("Ana"))
                .andExpect(jsonPath("$[0].sempreLiberado").value(false));

        enviar(token, "/alteracao-massa", "{\"ids\":[" + ana.getId() + "," + bruno.getId() + "],\"empresaId\":"
                + empresa.getId() + ",\"sempreLiberado\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"));
        enviar(token, "/alteracao-massa", "{\"ids\":[]}").andExpect(status().isBadRequest());

        String hoje = LocalDate.now().toString();
        enviar(token, "/alteracao-massa/justificativa", "{\"ids\":[" + ana.getId() + "],\"inicio\":\"" + hoje
                + "T08:00\",\"fim\":\"" + hoje + "T18:00\",\"texto\":\"Férias\"}")
                .andExpect(status().isOk());
        em.flush();
        em.clear();
        PedestreEntity depois = em.find(PedestreEntity.class, bruno.getId());
        assertThat(depois.getSempreLiberado()).isTrue();
        assertThat(depois.getEmpresa().getId()).isEqualTo(empresa.getId());

        mockMvc.perform(get("/restful-services/access/cadastros-erro/count").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/restful-services/access/cadastros-erro/999/refazer").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Este cadastro não pode ser refeito."));
    }

    private org.springframework.test.web.servlet.ResultActions enviar(String token, String caminho, String corpo)
            throws Exception {
        return mockMvc.perform(post("/restful-services/access" + caminho).contentType(MediaType.APPLICATION_JSON)
                .content(corpo).header("Authorization", "Bearer " + token));
    }

    private PedestreEntity pedestre(ClienteEntity c, String nome) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setStatus(Status.ATIVO);
        p.setTipo(TipoPedestre.PEDESTRE);
        p.setCliente(c);
        em.persist(p);
        return p;
    }
}
