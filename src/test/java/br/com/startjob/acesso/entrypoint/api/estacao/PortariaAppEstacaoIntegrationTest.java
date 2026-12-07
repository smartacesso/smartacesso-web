package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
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
import java.time.LocalDateTime;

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
class PortariaAppEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    @Test
    @DisplayName("Dentro agora, convite criado e listado, login do app aprovado")
    void portariaEApp() throws Exception {
        ClienteEntity cliente = new ClienteEntity();
        cliente.setNome("port");
        cliente.setNomeUnidadeOrganizacional("port" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        EmpresaEntity empresa = new EmpresaEntity();
        empresa.setNome("Apto 7");
        empresa.setStatus(Status.ATIVO);
        empresa.setCliente(cliente);
        em.persist(empresa);
        PedestreEntity ana = new PedestreEntity();
        ana.setNome("Ana");
        ana.setStatus(Status.ATIVO);
        ana.setTipo(TipoPedestre.PEDESTRE);
        ana.setCliente(cliente);
        ana.setEmpresa(empresa);
        em.persist(ana);
        AcessoEntity entrada = new AcessoEntity();
        entrada.setCliente(cliente);
        entrada.setPedestre(ana);
        entrada.setData(LocalDateTime.now().minusMinutes(30));
        entrada.setTipo("ATIVO");
        entrada.setSentido("ENTRADA");
        entrada.setEquipamento("Catraca");
        em.persist(entrada);
        CadastroExternoEntity pedido = new CadastroExternoEntity();
        pedido.setCliente(cliente);
        pedido.setTipo(TipoCadastroExterno.APP_LOGIN);
        pedido.setStatusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO);
        pedido.setNomeVisitante("Ana");
        pedido.setLoginApp("ana.app");
        pedido.setEmailApp("ana@exemplo.test");
        pedido.setSenhaApp("HASH");
        em.persist(pedido);
        em.flush();
        String token = jwtService.generateEstacaoToken(6L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());

        mockMvc.perform(get("/restful-services/access/portaria/dentro").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nome").value("Ana"))
                .andExpect(jsonPath("$[0].empresa").value("Apto 7"))
                .andExpect(jsonPath("$[0].alerta").value(false));

        String hoje = LocalDate.now().toString();
        mockMvc.perform(post("/restful-services/access/portaria/convites").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content("{\"empresaId\":" + empresa.getId() + ",\"nome\":\"Visita\",\"documento\":\"123\","
                                + "\"inicio\":\"" + hoje + "\",\"fim\":\"" + hoje + "\",\"modo\":\"QR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Visita"))
                .andExpect(jsonPath("$.qr").isString());
        mockMvc.perform(get("/restful-services/access/portaria/convites").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/restful-services/access/login-app/pendentes/count").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(post("/restful-services/access/login-app/" + pedido.getId() + "/aprovar").param("client", c)
                        .contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer " + token)
                        .content("{\"pedestreId\":" + ana.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Login aprovado."));
        em.flush();
        em.clear();
        assertThat(em.find(PedestreEntity.class, ana.getId()).getLogin()).isEqualTo("ana.app");
        mockMvc.perform(get("/restful-services/access/login-app/pendentes").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(0)));
    }
}
