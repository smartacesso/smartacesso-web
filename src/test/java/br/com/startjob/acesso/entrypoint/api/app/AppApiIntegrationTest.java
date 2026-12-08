package br.com.startjob.acesso.entrypoint.api.app;

import br.com.startjob.acesso.core.domain.notificacao.PushSendResult;
import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.PushNotificationClient;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.AvisoAppEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.CorrespondenciaEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.SolicitacaoLiberacaoEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import br.com.startjob.acesso.entrypoint.api.security.password.PasswordHasher;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AppApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private PasswordHasher passwordHasher;
    @MockitoBean
    private PushNotificationClient pushClient;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    private ClienteEntity cliente;
    private EmpresaEntity empresa;
    private PedestreEntity gestor;
    private PedestreEntity mae;
    private PedestreEntity filho;
    private PedestreEntity vizinho;
    private String unidade;

    @BeforeEach
    void dados() {
        unidade = "app" + System.nanoTime();
        cliente = new ClienteEntity();
        cliente.setNome("Condomínio");
        cliente.setNomeUnidadeOrganizacional(unidade);
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        empresa = new EmpresaEntity();
        empresa.setNome("Apto 12");
        empresa.setStatus(Status.ATIVO);
        empresa.setCliente(cliente);
        em.persist(empresa);
        gestor = pessoa("Gestora", "gestora" + unidade, PerfilAcessoApp.GERENCIAL);
        gestor.setEmpresa(empresa);
        mae = pessoa("Mãe", "mae" + unidade, PerfilAcessoApp.RESPONSAVEL);
        filho = pessoa("Filho", null, null);
        filho.getResponsaveis().add(mae);
        vizinho = pessoa("Vizinho", "vizinho" + unidade, PerfilAcessoApp.COMUM);
        em.flush();
        when(pushClient.send(anyString(), anyString(), anyString(), anyMap()))
                .thenReturn(new PushSendResult(true, "msg-1", null, false));
    }

    @Test
    @DisplayName("Token: sem token, token da web e token de estação são recusados com o formato do app")
    void autenticacao() throws Exception {
        mockMvc.perform(get("/restful-services/app/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_MISSING"));
        mockMvc.perform(get("/restful-services/app/me").header("Authorization", "Bearer "
                        + jwtService.generate(1L, unidade, "ADMINISTRADOR")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Token inválido"));
        mockMvc.perform(get("/restful-services/app/me").header("Authorization", "Bearer "
                        + jwtService.generateEstacaoToken(1L, cliente.getId(), "P", "p")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/restful-services/app/me").header("Authorization", "Bearer "
                        + jwtService.generateApp(mae.getId(), "nao-existe", "RESPONSAVEL")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Conta: me, troca de senha conferindo a atual, pedido de login e aparelho")
    void conta() throws Exception {
        String t = token(mae);
        mockMvc.perform(get("/restful-services/app/me").header("Authorization", "Bearer " + t))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Mãe"))
                .andExpect(jsonPath("$.cliente").value(unidade))
                .andExpect(jsonPath("$.perfil").value("RESPONSAVEL"));

        enviar(t, "/credenciais", "{\"senhaAtual\":\"errada\",\"login\":\"mae" + unidade + "\",\"novaSenha\":\"nova123\","
                + "\"confirmarSenha\":\"nova123\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PASSWORD"));
        enviar(t, "/credenciais", "{\"senhaAtual\":\"123456\",\"login\":\"vizinho" + unidade + "\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LOGIN_IN_USE"));
        enviar(t, "/credenciais", "{\"senhaAtual\":\"123456\",\"login\":\"mae" + unidade + "\",\"novaSenha\":\"nova123\","
                + "\"confirmarSenha\":\"nova123\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Senha atualizada."));
        em.flush();
        em.clear();
        assertThat(passwordHasher.matches("nova123", em.find(PedestreEntity.class, mae.getId()).getSenha())).isTrue();

        String pedido = "{\"cliente\":\"" + unidade.toUpperCase() + "\",\"nome\":\"Novo\",\"email\":\"novo@x.com\","
                + "\"login\":\"Novo" + unidade + "\",\"senha\":\"abcdef\"}";
        mockMvc.perform(post("/restful-services/app/solicitar-login").contentType(MediaType.APPLICATION_JSON)
                        .content(pedido))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("PENDING"));
        mockMvc.perform(post("/restful-services/app/solicitar-login").contentType(MediaType.APPLICATION_JSON)
                        .content(pedido))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LOGIN_PENDING"));
        mockMvc.perform(post("/restful-services/app/solicitar-login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cliente\":\"x\",\"nome\":\"a\",\"email\":\"sem-arroba\",\"login\":\"abc\","
                                + "\"senha\":\"abcdef\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_EMAIL"));

        enviar(t, "/device-token", "{\"fcmToken\":\"ExponentPushToken[abc]\",\"platform\":\"android\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EXPO_TOKEN_NOT_SUPPORTED"));
        enviar(t, "/device-token", "{\"fcmToken\":\"fcm-token-123456\",\"platform\":\"ANDROID\",\"appVersion\":\"2.0\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokensAtivos").value(1))
                .andExpect(jsonPath("$.tokenMascarado").value("fcm-...3456"));
        mockMvc.perform(get("/restful-services/app/push/status").header("Authorization", "Bearer " + t))
                .andExpect(jsonPath("$.tokens", hasSize(1)));
        mockMvc.perform(delete("/restful-services/app/device-token").contentType(MediaType.APPLICATION_JSON)
                        .content("{}").header("Authorization", "Bearer " + t))
                .andExpect(status().isOk());
        mockMvc.perform(get("/restful-services/app/push/status").header("Authorization", "Bearer " + t))
                .andExpect(jsonPath("$.tokensAtivos").value(0));
        enviar(t, "/push/test", "{\"fcmToken\":\"fcm-token-123456\"}").andExpect(status().isForbidden());
        enviar(token(gestor), "/push/test", "{\"fcmToken\":\"fcm-token-123456\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.messageId").value("msg-1"));
    }

    @Test
    @DisplayName("Listas: acessos por perfil, resumo, encomendas e retirada, avisos")
    void listas() throws Exception {
        LocalDateTime agora = LocalDateTime.now().minusMinutes(5);
        acesso(filho, agora);
        acesso(vizinho, agora.minusMinutes(1));
        CorrespondenciaEntity caixa = encomenda(vizinho);
        encomenda(mae);

        enviar(token(mae), "/acessos", "{\"pagina\":0,\"tamanho\":10}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].pedestre.nome").value("Filho"))
                .andExpect(jsonPath("$.content[0].data").value(containsString("+00:00")))
                .andExpect(jsonPath("$.hasMore").value(false));
        enviar(token(vizinho), "/acessos", "{}").andExpect(jsonPath("$.total").value(1));
        enviar(token(mae), "/acessos", "{\"dataInicio\":\"x\"}").andExpect(status().isBadRequest());
        enviar(token(mae), "/resumo", "").andExpect(jsonPath("$.acessosHoje").value(1))
                .andExpect(jsonPath("$.encomendasPendentes").value(1));
        enviar(token(gestor), "/resumo", "").andExpect(jsonPath("$.encomendasPendentes").value(2));

        enviar(token(gestor), "/encomendas", "{\"status\":\"DISPONIVEL\"}")
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].podeConfirmarRetirada").value(true));
        String retirada = "{\"id\":" + caixa.getId() + ",\"nomeQuemRetirou\":\"Vizinho\",\"documentoQuemRetirou\":\"1\"}";
        enviar(token(mae), "/encomendas/confirmar-retirada", retirada)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        enviar(token(vizinho), "/encomendas/confirmar-retirada", retirada)
                .andExpect(status().isOk()).andExpect(jsonPath("$.confirmaRetirada").value("S"))
                .andExpect(jsonPath("$.podeConfirmarRetirada").value(false));
        enviar(token(vizinho), "/encomendas/confirmar-retirada", retirada)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("ALREADY_CONFIRMED"));
        enviar(token(vizinho), "/encomendas", "{\"status\":\"ENTREGUE\"}").andExpect(jsonPath("$.total").value(1));

        enviar(token(mae), "/avisos/salvar", "{\"titulo\":\"x\"}").andExpect(status().isForbidden());
        enviar(token(gestor), "/avisos/salvar", "{\"titulo\":\"Piscina\",\"descricao\":\"Fechada\","
                + "\"dataPublicacao\":\"2026-01-10 08:00:00\",\"imagemBase64\":\"data:image/png;base64,iVBORw0KGgo=\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.temImagem").value(true));
        String lista = enviar(token(mae), "/avisos", "{\"busca\":\"pisc\"}")
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andReturn().getResponse().getContentAsString();
        Long idAviso = em.createQuery("select a.id from AvisoAppEntity a where a.cliente.id = :c", Long.class)
                .setParameter("c", cliente.getId()).getSingleResult();
        assertThat(lista).contains("Piscina");
        mockMvc.perform(get("/restful-services/app/avisos/" + idAviso + "/imagem")
                        .header("Authorization", "Bearer " + token(mae)))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_JPEG));
        mockMvc.perform(delete("/restful-services/app/avisos/" + idAviso).header("Authorization", "Bearer " + token(gestor)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/restful-services/app/avisos/" + idAviso).header("Authorization", "Bearer " + token(gestor)))
                .andExpect(status().isNotFound());
        em.flush();
        em.clear();
        assertThat(em.find(AvisoAppEntity.class, idAviso).getRemovido()).isTrue();
    }

    @Test
    @DisplayName("Portaria: visitante, empresas, convite, link de convite e decisão de exceção")
    void portaria() throws Exception {
        String g = token(gestor);
        enviar(token(vizinho), "/cadastrar", "{\"nome\":\"x\"}").andExpect(status().isForbidden());
        enviar(g, "/cadastrar", "{\"nome\":\"Visita\",\"cpf\":\"123.456.789-00\",\"celular\":\"11\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.cpf").value("12345678900"));
        mockMvc.perform(get("/restful-services/app/empresas").header("Authorization", "Bearer " + g))
                .andExpect(jsonPath("$[0].nome").value("Apto 12"));

        long inicio = LocalDateTime.now().minusMinutes(1).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long fim = inicio + 3_600_000L;
        enviar(g, "/visitante/convite", "{\"nome\":\"Tia\",\"idEmpresa\":" + empresa.getId() + ",\"inicio\":" + inicio
                + ",\"fim\":" + fim + ",\"modo\":\"QR\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.fim").isNumber());
        enviar(g, "/visitante/convite", "{\"nome\":\"Tia\",\"inicio\":" + fim + ",\"fim\":" + inicio + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PARAMS"));
        mockMvc.perform(get("/restful-services/app/visitante/convites").header("Authorization", "Bearer " + g))
                .andExpect(jsonPath("$", hasSize(1)));
        enviar(g, "/visitante/link-convite", "{\"idEmpresa\":" + empresa.getId() + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.link").value(containsString("idEmpresa=" + empresa.getId())));
        enviar(g, "/visitante/link-convite", "{\"idEmpresa\":999999}").andExpect(status().isBadRequest());

        SolicitacaoLiberacaoEntity pedido = new SolicitacaoLiberacaoEntity();
        pedido.setCliente(cliente);
        pedido.setPedestre(vizinho);
        pedido.setEquipamento("Catraca 1");
        pedido.setMotivo("Esqueceu");
        pedido.setStatus("PENDENTE");
        pedido.setDataPedido(LocalDateTime.now());
        em.persist(pedido);
        em.flush();
        mockMvc.perform(get("/restful-services/app/excecoes").header("Authorization", "Bearer " + g))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].nome").value("Vizinho"));
        enviar(g, "/excecoes/" + pedido.getId() + "/decidir", "{\"aprovar\":true}").andExpect(status().isBadRequest());
        enviar(g, "/excecoes/" + pedido.getId() + "/decidir", "{\"aprovar\":true,\"motivo\":\"Conhecido\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
        em.flush();
        em.clear();
        SolicitacaoLiberacaoEntity decidido = em.find(SolicitacaoLiberacaoEntity.class, pedido.getId());
        assertThat(decidido.getStatus()).isEqualTo("APROVADA");
        assertThat(decidido.getAcesso()).isNotNull();
        assertThat(decidido.getAprovador().getId()).isEqualTo(gestor.getId());
        mockMvc.perform(get("/restful-services/app/excecoes").header("Authorization", "Bearer " + g))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    private ResultActions enviar(String token, String caminho, String corpo) throws Exception {
        return mockMvc.perform(post("/restful-services/app" + caminho).contentType(MediaType.APPLICATION_JSON)
                .content(corpo).header("Authorization", "Bearer " + token));
    }

    private String token(PedestreEntity p) {
        return jwtService.generateApp(p.getId(), unidade, p.getPerfilApp().name());
    }

    private PedestreEntity pessoa(String nome, String login, PerfilAcessoApp perfil) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setStatus(Status.ATIVO);
        p.setTipo(TipoPedestre.PEDESTRE);
        p.setCliente(cliente);
        p.setLogin(login);
        p.setPerfilApp(perfil);
        if (login != null) {
            p.setSenha(passwordHasher.hash("123456"));
        }
        em.persist(p);
        return p;
    }

    private void acesso(PedestreEntity p, LocalDateTime data) {
        AcessoEntity a = new AcessoEntity();
        a.setCliente(cliente);
        a.setPedestre(p);
        a.setData(data);
        a.setTipo("ATIVO");
        a.setSentido("ENTRADA");
        a.setLocal("Portaria");
        em.persist(a);
    }

    private CorrespondenciaEntity encomenda(PedestreEntity destino) {
        CorrespondenciaEntity c = new CorrespondenciaEntity();
        c.setCliente(cliente);
        c.setDestinatario(destino);
        c.setTipo("PACOTE");
        c.setDataRecebimento(LocalDateTime.now().minusHours(1));
        em.persist(c);
        return c;
    }
}
