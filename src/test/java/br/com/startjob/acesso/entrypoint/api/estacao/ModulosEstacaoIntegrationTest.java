package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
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
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ModulosEstacaoIntegrationTest {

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
    @DisplayName("Totem: lista e conta pendentes do cliente; recusa exige motivo; outro cliente não aparece")
    void totem() throws Exception {
        ClienteEntity cliente = cliente("tot");
        EmpresaEntity empresa = new EmpresaEntity();
        empresa.setNome("Apto 12");
        empresa.setStatus(Status.ATIVO);
        empresa.setCliente(cliente);
        em.persist(empresa);
        CadastroExternoEntity pendente = solicitacao(cliente, empresa, "Vera");
        solicitacao(cliente("outro"), null, "Alheia");
        em.flush();
        String token = jwtService.generateEstacaoToken(3L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());

        mockMvc.perform(get("/restful-services/access/totem/pendentes").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nome").value("Vera"))
                .andExpect(jsonPath("$[0].empresa").value("Apto 12"))
                .andExpect(jsonPath("$[0].fotoBase64").isString());
        mockMvc.perform(get("/restful-services/access/totem/pendentes/count").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(post("/restful-services/access/totem/" + pendente.getId() + "/recusar").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).content("{}").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Informe o motivo da recusa."));
        mockMvc.perform(post("/restful-services/access/totem/" + pendente.getId() + "/recusar").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Não autorizado\"}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECUSADO"));
        mockMvc.perform(get("/restful-services/access/totem/pendentes/count").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    @DisplayName("Regra: cria com o unique id da estação, edita pelo unique id, consulta e remove")
    void regras() throws Exception {
        ClienteEntity cliente = cliente("reg");
        em.flush();
        String token = jwtService.generateEstacaoToken(3L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());
        String uuid = UUID.randomUUID().toString();

        String criada = mockMvc.perform(post("/restful-services/access/saveRegra").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content("{\"nome\":\"Comercial\",\"status\":\"ATIVO\",\"tipo\":\"ACESSO_HORARIO\","
                                + "\"tipoPedestre\":\"AMBOS\",\"uniqueId\":\"" + uuid + "\",\"horarios\":[{\"nome\":\"Manhã\","
                                + "\"status\":\"ATIVO\",\"diasSemana\":\"23456\",\"horarioInicio\":\"08:00\",\"horarioFim\":\"12:00\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uniqueId").value(uuid))
                .andExpect(jsonPath("$.horarios", hasSize(1)))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(criada).get("id").asLong();
        verify(desktopSyncGateway, atLeastOnce()).notificarSyncImediato(anyLong());

        mockMvc.perform(post("/restful-services/access/saveRegra").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content("{\"nome\":\"Comercial 2\",\"status\":\"ATIVO\",\"tipo\":\"ACESSO_CREDITO\","
                                + "\"tipoPedestre\":\"AMBOS\",\"qtdeDeCreditos\":5,\"uniqueId\":\"" + uuid + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nome").value("Comercial 2"))
                .andExpect(jsonPath("$.qtdeDeCreditos").value(5));

        mockMvc.perform(post("/restful-services/access/saveRegra").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content("{\"nome\":\"X\",\"status\":\"ATIVO\",\"tipo\":\"INEXISTENTE\",\"tipoPedestre\":\"AMBOS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Tipo, status ou tipo de pedestre inválido."));

        mockMvc.perform(get("/restful-services/access/requestRegra").param("client", c).param("uniqueId", uuid)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("ACESSO_CREDITO"));
        mockMvc.perform(post("/restful-services/access/removeRegra").param("client", c).param("id", String.valueOf(id))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/restful-services/access/requestRegra").param("client", c).param("id", String.valueOf(id))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    private CadastroExternoEntity solicitacao(ClienteEntity c, EmpresaEntity empresa, String nome) {
        CadastroExternoEntity s = new CadastroExternoEntity();
        s.setCliente(c);
        s.setEmpresa(empresa);
        s.setTipo(TipoCadastroExterno.TOTEM_VISITANTE);
        s.setStatusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO);
        s.setToken(System.currentTimeMillis() + 86_400_000L);
        s.setCpfVisitante("11122233344");
        s.setNomeVisitante(nome);
        s.setPrimeiraFoto(new byte[]{1, 2, 3});
        em.persist(s);
        return s;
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
