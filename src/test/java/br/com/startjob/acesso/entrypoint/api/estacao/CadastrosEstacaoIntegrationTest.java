package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CadastrosEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    @Test
    @DisplayName("Empresas: cria, edita, acrescenta componentes; empresa de outro cliente não muda")
    void empresas() throws Exception {
        ClienteEntity cliente = cliente("emp");
        EmpresaEntity alheia = new EmpresaEntity();
        alheia.setNome("Alheia");
        alheia.setStatus(Status.ATIVO);
        alheia.setCliente(cliente("outro"));
        em.persist(alheia);
        em.flush();
        String token = jwtService.generateEstacaoToken(5L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());

        enviar(token, "/empresas", "{\"nome\":\"Apto 101\",\"extra\":\"12345678000199\"}").andExpect(status().isOk());
        Long id = em.createQuery("select e.id from EmpresaEntity e where e.cliente.id = :c", Long.class)
                .setParameter("c", cliente.getId()).getSingleResult();
        enviar(token, "/empresas", "{\"id\":" + id + ",\"nome\":\"Apto 101 B\",\"status\":\"ATIVO\"}").andExpect(status().isOk());
        enviar(token, "/empresas", "{\"id\":" + alheia.getId() + ",\"nome\":\"Roubada\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Empresa não encontrada."));

        enviar(token, "/empresas/" + id + "/componentes", "{\"tipo\":\"CARGO\",\"nome\":\"Morador\"}").andExpect(status().isOk());
        enviar(token, "/empresas/" + id + "/componentes", "{\"tipo\":\"DEPARTAMENTO\",\"nome\":\"Bloco A\"}").andExpect(status().isOk());
        enviar(token, "/empresas/" + id + "/componentes", "{\"tipo\":\"OUTRO\",\"nome\":\"X\"}")
                .andExpect(status().isBadRequest());
        em.flush();
        em.clear();

        mockMvc.perform(get("/restful-services/access/empresas/" + id + "/componentes").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cargos[0].nome").value("Morador"))
                .andExpect(jsonPath("$.departamentos[0].nome").value("Bloco A"))
                .andExpect(jsonPath("$.centros", hasSize(0)));
        mockMvc.perform(get("/restful-services/access/empresas").param("client", c).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[*].nome", hasItem("Apto 101 B")))
                .andExpect(jsonPath("$[*].nome", not(hasItem("Alheia"))))
                .andExpect(jsonPath("$[0].extra").value("12345678000199"));
    }

    @Test
    @DisplayName("Responsáveis: login novo exige senha de 6, edição mantém os outros dados")
    void responsaveis() throws Exception {
        ClienteEntity cliente = cliente("resp");
        em.flush();
        String token = jwtService.generateEstacaoToken(5L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());

        enviar(token, "/responsaveis", "{\"nome\":\"Carla\",\"login\":\"carla\",\"senha\":\"123\"}")
                .andExpect(status().isBadRequest());
        enviar(token, "/responsaveis", "{\"nome\":\"Carla\",\"login\":\"carla\",\"senha\":\"123456\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Responsável salvo."));
        String lista = mockMvc.perform(get("/restful-services/access/responsaveis").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].login").value("carla"))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(lista.replaceAll("(?s).*\"id\":(\\d+).*", "$1"));
        enviar(token, "/responsaveis", "{\"id\":" + id + ",\"nome\":\"Carla Dias\",\"login\":\"carla\",\"status\":\"INATIVO\"}")
                .andExpect(status().isOk());
        mockMvc.perform(get("/restful-services/access/responsaveis").param("client", c).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].nome").value("Carla Dias"))
                .andExpect(jsonPath("$[0].status").value("INATIVO"))
                .andExpect(jsonPath("$[0].senha").doesNotExist());
    }

    private org.springframework.test.web.servlet.ResultActions enviar(String token, String caminho, String corpo)
            throws Exception {
        return mockMvc.perform(post("/restful-services/access" + caminho).contentType(MediaType.APPLICATION_JSON)
                .content(corpo).header("Authorization", "Bearer " + token));
    }

    private ClienteEntity cliente(String prefixo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(prefixo);
        c.setNomeUnidadeOrganizacional(prefixo + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }
}
