package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoEntity;
import br.com.startjob.acesso.dataprovider.entity.ParametroEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdministracaoEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    @Test
    @DisplayName("Usuários: cria com senha forte, edita sem trocar senha, não mexe em usuário de outro cliente")
    void usuarios() throws Exception {
        ClienteEntity cliente = cliente("adm");
        UsuarioEntity alheio = usuario(cliente("outro"), "alheio");
        em.flush();
        String token = jwtService.generateEstacaoToken(4L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());

        enviar(token, "/usuarios", "{\"nome\":\"Ana\",\"login\":\"ana\",\"perfil\":\"OPERADOR\",\"senha\":\"fraca\"}")
                .andExpect(status().isBadRequest());
        enviar(token, "/usuarios", "{\"nome\":\"Ana\",\"login\":\"ana\",\"perfil\":\"OPERADOR\",\"senha\":\"Forte@123\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"));
        UsuarioEntity ana = em.createQuery("select u from UsuarioEntity u where u.login = 'ana' and u.cliente.id = :c",
                UsuarioEntity.class).setParameter("c", cliente.getId()).getSingleResult();
        String hash = ana.getSenha();
        assertThat(hash).isNotEqualTo("Forte@123");

        enviar(token, "/usuarios", "{\"id\":" + ana.getId() + ",\"nome\":\"Ana Souza\",\"login\":\"ana\",\"status\":\"INATIVO\"}")
                .andExpect(status().isOk());
        enviar(token, "/usuarios", "{\"id\":" + alheio.getId() + ",\"nome\":\"Roubado\",\"login\":\"x\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Usuário não encontrado."));
        em.flush();
        em.clear();
        UsuarioEntity editada = em.find(UsuarioEntity.class, ana.getId());
        assertThat(editada.getNome()).isEqualTo("Ana Souza");
        assertThat(editada.getStatus()).isEqualTo(Status.INATIVO);
        assertThat(editada.getSenha()).isEqualTo(hash);
        assertThat(em.find(UsuarioEntity.class, alheio.getId()).getNome()).isEqualTo("alheio");

        mockMvc.perform(get("/restful-services/access/usuarios").param("client", c).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].login", hasItem("ana")))
                .andExpect(jsonPath("$[*].login", not(hasItem("alheio"))))
                .andExpect(jsonPath("$[0].senha").doesNotExist());
    }

    @Test
    @DisplayName("Estações, parâmetros e matriz: edição pelo desktop e leitura no formato do legado")
    void estacoesParametrosMatriz() throws Exception {
        ClienteEntity cliente = cliente("cfg");
        EstacaoEntity estacao = new EstacaoEntity();
        estacao.setNome("Portaria");
        estacao.setLogin("portaria");
        estacao.setStatus(Status.ATIVO);
        estacao.setCliente(cliente);
        em.persist(estacao);
        ParametroEntity p = new ParametroEntity();
        p.setNome("Tempo de liberação");
        p.setValor("5");
        p.setCliente(cliente);
        em.persist(p);
        em.flush();
        String token = jwtService.generateEstacaoToken(4L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());

        enviar(token, "/estacoes", "{\"id\":" + estacao.getId() + ",\"nome\":\"Portaria Norte\"}").andExpect(status().isOk());
        enviar(token, "/estacoes", "{\"nome\":\"Nova\"}").andExpect(status().isBadRequest());
        mockMvc.perform(get("/restful-services/access/estacoes").param("client", c).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].nome").value("Portaria Norte"));

        enviar(token, "/parametros", "{\"nome\":\"Tempo de liberação\",\"valor\":\"8\"}").andExpect(status().isOk());
        em.flush();
        em.clear();
        List<ParametroEntity> ps = em.createQuery("select p from ParametroEntity p where p.cliente.id = :c "
                + "and p.nome = 'Tempo de liberação'", ParametroEntity.class).setParameter("c", cliente.getId()).getResultList();
        assertThat(ps).hasSize(1);
        assertThat(ps.getFirst().getValor()).isEqualTo("8");

        String linha = mockMvc.perform(get("/restful-services/access/matriz-permissoes").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigo").isString())
                .andReturn().getResponse().getContentAsString();
        assertThat(linha).contains("\"administrador\"");
        enviar(token, "/matriz-permissoes", "[{\"codigo\":\"WEB_PEDESTRE_VER\",\"administrador\":true,\"porteiro\":true}]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Permissões salvas."));
    }

    @Test
    @DisplayName("Tela de parâmetros: seções com editor e valor; grava ignorando nome desconhecido")
    void telaParametros() throws Exception {
        ClienteEntity cliente = cliente("tela");
        em.flush();
        String token = jwtService.generateEstacaoToken(4L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());

        String tela = mockMvc.perform(get("/restful-services/access/parametros/tela").param("client", c)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secoes[0].parametros[0].editor").isString())
                .andExpect(jsonPath("$.camposObrigatorios[0].valor").value("data.nascimento"))
                .andReturn().getResponse().getContentAsString();
        assertThat(tela).contains("\"editor\":\"booleano\"");

        enviar(token, "/parametros/tela", "[{\"nome\":\"Habilitar envio face hikivision\",\"valor\":\"true\"},"
                + "{\"nome\":\"Nao existe\",\"valor\":\"x\"}]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Parâmetros salvos."));
        em.flush();
        em.clear();
        String valor = em.createQuery("select p.valor from ParametroEntity p where p.cliente.id = :c "
                        + "and p.nome = 'Habilitar envio face hikivision'", String.class)
                .setParameter("c", cliente.getId()).getSingleResult();
        assertThat(valor).isEqualTo("true");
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

    private UsuarioEntity usuario(ClienteEntity c, String login) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNome(login);
        u.setLogin(login);
        u.setSenha("HASH");
        u.setStatus(Status.ATIVO);
        u.setPerfil(PerfilAcesso.OPERADOR);
        u.setCliente(c);
        em.persist(u);
        return u;
    }
}
