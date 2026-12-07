package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoSaudeEntity;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class HeartbeatIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private AppPushNotificationUseCase push;

    private ClienteEntity cliente;
    private String token;

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("hb");
        cliente.setNomeUnidadeOrganizacional("hb" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        token = jwtService.generateEstacaoToken(42L, cliente.getId(), "Portaria", "portaria");
    }

    @Test
    @DisplayName("Uma linha por estação; crítica avisa uma vez, até voltar ao normal")
    void batimentos() throws Exception {
        String agora = String.valueOf(System.currentTimeMillis());
        String ok = "{\"nome\":\"Portaria\",\"coreOnline\":true,\"topdataOnline\":true,"
                + "\"catracas\":\"Inner 1:CONNECTED\",\"syncIntervaloMin\":5,\"relogioEpoch\":" + agora
                + ",\"tempoRealConectado\":true,\"versaoCore\":\"1.2.3\"}";
        String critica = "{\"nome\":\"Portaria\",\"coreOnline\":true,\"topdataOnline\":false,"
                + "\"catracas\":\"Inner 1:DISCONNECTED\",\"syncIntervaloMin\":5}";

        enviar(ok);
        enviar(critica);
        enviar(critica);

        List<EstacaoSaudeEntity> linhas = linhas();
        assertThat(linhas).hasSize(1);
        EstacaoSaudeEntity s = linhas.getFirst();
        assertThat(s.getIdEstacao()).isEqualTo(42L);
        assertThat(s.getCritico()).isTrue();
        assertThat(s.getMotivoCritico()).contains("TopData parado");
        // como o legado, cada batimento regrava os indicadores: o que não veio fica nulo
        assertThat(s.getVersaoCore()).isNull();
        verify(push, times(1)).enviarParaPedestres(anyList(), eq("Estação crítica"), any(), anyMap());

        enviar(ok);
        assertThat(linhas().getFirst().getCritico()).isFalse();
        assertThat(linhas().getFirst().getAlertaEnviado()).isFalse();
        assertThat(linhas().getFirst().getVersaoCore()).isEqualTo("1.2.3");
    }

    private void enviar(String corpo) throws Exception {
        mockMvc.perform(post("/restful-services/access/heartbeat").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"ok\":true}"));
    }

    private List<EstacaoSaudeEntity> linhas() {
        em.flush();
        return em.createQuery("select s from EstacaoSaudeEntity s where s.cliente.id = :c", EstacaoSaudeEntity.class)
                .setParameter("c", cliente.getId()).getResultList();
    }
}
