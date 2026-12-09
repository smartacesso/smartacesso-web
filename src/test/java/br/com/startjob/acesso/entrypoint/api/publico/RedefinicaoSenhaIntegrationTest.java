package br.com.startjob.acesso.entrypoint.api.publico;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.EmailGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.password.PasswordHasher;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@TestPropertySource(properties = "smartacesso.legado.url-publica=https://painel.exemplo/")
class RedefinicaoSenhaIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private PasswordHasher hasher;
    @MockitoBean
    private EmailGateway email;

    private UsuarioEntity usuario;

    @BeforeEach
    void dados() {
        when(email.configurado()).thenReturn(true);
        ClienteEntity cliente = new ClienteEntity();
        cliente.setNome("Condomínio Senha");
        cliente.setNomeUnidadeOrganizacional("senha" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        usuario = new UsuarioEntity();
        usuario.setNome("Gestora");
        usuario.setLogin("gestora");
        usuario.setEmail("Gestora@Exemplo.com");
        usuario.setSenha(hasher.hash("antiga1"));
        usuario.setStatus(Status.ATIVO);
        usuario.setPerfil(PerfilAcesso.ADMINISTRADOR);
        usuario.setAcessaWeb(true);
        usuario.setCliente(cliente);
        em.persist(usuario);
        em.flush();
    }

    @Test
    void pedeLinkTrocaSenhaEOLinkNaoValeDuasVezes() throws Exception {
        postar("esqueci", "{\"email\":\" gestora@exemplo.com \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Se o e-mail")));
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(email).enviarHtml(eq("Gestora@Exemplo.com"), eq("Troca de senha do painel"), html.capture());
        Matcher m = Pattern.compile("redefinir-senha\\?id=(\\d+)&amp;token=([A-Za-z0-9_-]+)").matcher(html.getValue());
        assertThat(m.find()).isTrue();
        String id = m.group(1);
        String token = m.group(2);
        assertThat(id).isEqualTo(String.valueOf(usuario.getId()));

        postar("link", "{\"id\":" + id + ",\"token\":\"" + token + "\"}").andExpect(status().isOk());
        postar("link", "{\"id\":" + id + ",\"token\":\"errado\"}").andExpect(status().isBadRequest());
        postar("redefinir", "{\"id\":" + id + ",\"token\":\"" + token + "\",\"senha\":\"nova123\",\"confirmacao\":\"outra\"}")
                .andExpect(status().isBadRequest());
        postar("redefinir", "{\"id\":" + id + ",\"token\":\"" + token + "\",\"senha\":\"nova123\",\"confirmacao\":\"nova123\"}")
                .andExpect(status().isOk());

        em.flush();
        em.clear();
        UsuarioEntity salvo = em.find(UsuarioEntity.class, usuario.getId());
        assertThat(hasher.matches("nova123", salvo.getSenha())).isTrue();
        assertThat(salvo.getToken()).isNull();
        postar("redefinir", "{\"id\":" + id + ",\"token\":\"" + token + "\",\"senha\":\"de-novo1\",\"confirmacao\":\"de-novo1\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void emailDesconhecidoRecebeAMesmaRespostaSemEnvio() throws Exception {
        postar("esqueci", "{\"email\":\"ninguem@exemplo.com\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Se o e-mail")));
        verify(email, never()).enviarHtml(anyString(), anyString(), anyString());
        postar("esqueci", "{\"email\":\"sem-arroba\"}").andExpect(status().isBadRequest());
    }

    private ResultActions postar(String caminho, String corpo) throws Exception {
        return mockMvc.perform(post("/api/v1/public/senha/" + caminho)
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }
}
