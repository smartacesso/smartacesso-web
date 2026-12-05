package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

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
class AprovacaoLoginAppIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;

    private ClienteEntity cliente;
    private PedestreEntity ana;
    private PedestreEntity bia;
    private CadastroExternoEntity pedidoAna;
    private String tokenAdmin;

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Condomínio App");
        cliente.setNomeUnidadeOrganizacional("app-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        ana = pessoa("Ana Morador", "ana@exemplo.com", null);
        bia = pessoa("Bia Morador", null, "bia.login");
        pedidoAna = pedido("Ana do app", "ANA@exemplo.com", "ana.app");

        UsuarioEntity admin = new UsuarioEntity();
        admin.setNome("admin");
        admin.setLogin("admin.app." + System.nanoTime());
        admin.setSenha("HASH");
        admin.setStatus(Status.ATIVO);
        admin.setPerfil(PerfilAcesso.ADMINISTRADOR);
        admin.setCliente(cliente);
        em.persist(admin);
        em.flush();
        tokenAdmin = jwtService.generate(admin.getId(), cliente.getNomeUnidadeOrganizacional(), "ADMINISTRADOR");
    }

    @Test
    @DisplayName("Lista com sugestão pelo e-mail, aprova gravando login, senha e perfil e limpa a senha do pedido")
    void aprova() throws Exception {
        mockMvc.perform(get("/api/v1/aprovacoes-login-app").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].login").value("ana.app"))
                .andExpect(jsonPath("$.content[0].sugestao.nome").value("Ana Morador"));
        mockMvc.perform(get("/api/v1/aprovacoes-login-app/pendentes/count").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(post("/api/v1/aprovacoes-login-app/" + pedidoAna.getId() + "/aprovar")
                        .header("Authorization", "Bearer " + tokenAdmin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idPedestre\":%d,\"perfil\":\"GERENCIAL\"}".formatted(ana.getId())))
                .andExpect(status().isNoContent());

        em.flush();
        em.clear();
        PedestreEntity depois = em.find(PedestreEntity.class, ana.getId());
        assertThat(depois.getLogin()).isEqualTo("ana.app");
        assertThat(depois.getSenha()).isEqualTo("SENHA-CIFRADA-DO-APP");
        assertThat(depois.getPerfilApp()).isEqualTo(PerfilAcessoApp.GERENCIAL);
        CadastroExternoEntity pedido = em.find(CadastroExternoEntity.class, pedidoAna.getId());
        assertThat(pedido.getStatusCadastroExterno()).isEqualTo(StatusCadastroExterno.APROVADO);
        assertThat(pedido.getSenhaApp()).isNull();
        assertThat(pedido.getDataDecisao()).isNotNull();

        mockMvc.perform(post("/api/v1/aprovacoes-login-app/" + pedidoAna.getId() + "/aprovar")
                        .header("Authorization", "Bearer " + tokenAdmin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idPedestre\":%d}".formatted(ana.getId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Recusa login já usado por outro cadastro e exige motivo para recusar")
    void loginEmUsoERecusa() throws Exception {
        CadastroExternoEntity pedidoBia = pedido("Outra", null, "bia.login");
        em.flush();
        mockMvc.perform(post("/api/v1/aprovacoes-login-app/" + pedidoBia.getId() + "/aprovar")
                        .header("Authorization", "Bearer " + tokenAdmin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idPedestre\":%d}".formatted(ana.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("O login \"bia.login\" já está em uso."));

        mockMvc.perform(post("/api/v1/aprovacoes-login-app/" + pedidoBia.getId() + "/recusar")
                        .header("Authorization", "Bearer " + tokenAdmin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\" \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/aprovacoes-login-app/" + pedidoBia.getId() + "/recusar")
                        .header("Authorization", "Bearer " + tokenAdmin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Não é morador\"}"))
                .andExpect(status().isNoContent());
        em.flush();
        em.clear();
        CadastroExternoEntity recusado = em.find(CadastroExternoEntity.class, pedidoBia.getId());
        assertThat(recusado.getStatusCadastroExterno()).isEqualTo(StatusCadastroExterno.RECUSADO);
        assertThat(recusado.getMotivoRecusa()).isEqualTo("Não é morador");
        assertThat(recusado.getSenhaApp()).isNull();
        assertThat(em.find(PedestreEntity.class, bia.getId()).getLogin()).isEqualTo("bia.login");
    }

    private PedestreEntity pessoa(String nome, String email, String login) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setTipo(TipoPedestre.PEDESTRE);
        p.setStatus(Status.ATIVO);
        p.setCliente(cliente);
        p.setEmail(email);
        p.setLogin(login);
        em.persist(p);
        return p;
    }

    private CadastroExternoEntity pedido(String nome, String email, String login) {
        CadastroExternoEntity c = new CadastroExternoEntity();
        c.setCliente(cliente);
        c.setTipo(TipoCadastroExterno.APP_LOGIN);
        c.setStatusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO);
        c.setNomeVisitante(nome);
        c.setEmailApp(email);
        c.setLoginApp(login);
        c.setSenhaApp("SENHA-CIFRADA-DO-APP");
        em.persist(c);
        return c;
    }
}
