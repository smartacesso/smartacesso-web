package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.desktop.ResultadoSyncDesktop;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CadastrosComErroIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSync;

    private ClienteEntity cliente;
    private PedestreEntity ana;
    private PedestreEntity bia;
    private CadastroExternoEntity erroAna;
    private CadastroExternoEntity erroBia;
    private CadastroExternoEntity erroSemPessoa;
    private String token;

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Condomínio Erro");
        cliente.setNomeUnidadeOrganizacional("erro-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        ana = pessoa("Ana Erro");
        bia = pessoa("Bia Erro");
        erroAna = erro(ana, null, TipoCadastroExterno.CADASTRO_INTERNO_COMPLETO);
        erroBia = erro(bia, null, TipoCadastroExterno.CADASTRO_INTERNO_SIMPLIFICADO);
        erroSemPessoa = erro(null, "Carlos sem gravar", TipoCadastroExterno.CADASTRO_INTERNO_COMPLETO);
        CadastroExternoEntity totem = erro(null, "Totem não entra", TipoCadastroExterno.TOTEM_VISITANTE);
        totem.setStatusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO);

        UsuarioEntity admin = new UsuarioEntity();
        admin.setNome("admin");
        admin.setLogin("admin.erro." + System.nanoTime());
        admin.setSenha("HASH");
        admin.setStatus(Status.ATIVO);
        admin.setPerfil(PerfilAcesso.ADMINISTRADOR);
        admin.setCliente(cliente);
        em.persist(admin);
        em.flush();
        token = jwtService.generate(admin.getId(), cliente.getNomeUnidadeOrganizacional(), "ADMINISTRADOR");
    }

    @Test
    @DisplayName("Lista só os internos em erro; reprocessar resolve quem foi entregue e conta os sem pessoa")
    void listaEReprocessa() throws Exception {
        mockMvc.perform(get("/api/v1/cadastros-erro").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[?(@.nome == 'Carlos sem gravar')].podeReprocessar").value(false))
                .andExpect(jsonPath("$[?(@.nome == 'Bia Erro')].origem").value("Cadastro simplificado"));

        when(desktopSync.isClienteConectado(cliente.getId())).thenReturn(true);
        when(desktopSync.notificarCadastro(any(), anyBoolean(), eq(true))).thenAnswer(inv ->
                "Ana Erro".equals(((br.com.startjob.acesso.core.domain.pedestre.Pedestre) inv.getArgument(0)).getNome())
                        ? ResultadoSyncDesktop.ok() : ResultadoSyncDesktop.falha("timeout"));

        mockMvc.perform(post("/api/v1/cadastros-erro/reprocessar").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.sucesso").value(1))
                .andExpect(jsonPath("$.falhas").value(1))
                .andExpect(jsonPath("$.ignorados").value(1));
        em.flush();
        em.clear();
        assertThat(em.find(CadastroExternoEntity.class, erroAna.getId()).getStatusCadastroExterno())
                .isEqualTo(StatusCadastroExterno.PROCESSADO);
        assertThat(em.find(CadastroExternoEntity.class, erroBia.getId()).getObservacaoTotem())
                .startsWith("Reprocessamento: falha");
        mockMvc.perform(get("/api/v1/cadastros-erro/count").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    @DisplayName("Sem estação conectada nada é resolvido; descartar exclui a pessoa e tira o erro da fila")
    void semConexaoEDescartar() throws Exception {
        when(desktopSync.isClienteConectado(cliente.getId())).thenReturn(false);
        mockMvc.perform(post("/api/v1/cadastros-erro/reprocessar").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.semConexao").value(2))
                .andExpect(jsonPath("$.sucesso").value(0));

        mockMvc.perform(post("/api/v1/cadastros-erro/" + erroBia.getId() + "/descartar").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/cadastros-erro/" + erroSemPessoa.getId() + "/descartar").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        em.flush();
        em.clear();
        assertThat(em.find(PedestreEntity.class, bia.getId()).getRemovido()).isTrue();
        CadastroExternoEntity descartado = em.find(CadastroExternoEntity.class, erroBia.getId());
        assertThat(descartado.getStatusCadastroExterno()).isEqualTo(StatusCadastroExterno.RECUSADO);
        assertThat(descartado.getMotivoRecusa()).isEqualTo("Descartado pelo operador");
        mockMvc.perform(get("/api/v1/cadastros-erro").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nome").value("Ana Erro"));
    }

    private PedestreEntity pessoa(String nome) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setTipo(TipoPedestre.PEDESTRE);
        p.setStatus(Status.ATIVO);
        p.setCliente(cliente);
        em.persist(p);
        return p;
    }

    private CadastroExternoEntity erro(PedestreEntity p, String nome, TipoCadastroExterno tipo) {
        CadastroExternoEntity c = new CadastroExternoEntity();
        c.setCliente(cliente);
        c.setPedestre(p);
        c.setNomeVisitante(nome != null ? nome : p.getNome());
        c.setTipo(tipo);
        c.setStatusCadastroExterno(StatusCadastroExterno.ERRO);
        c.setObservacaoTotem("Falha ao enviar facial");
        em.persist(c);
        return c;
    }
}
