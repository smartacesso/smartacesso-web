package br.com.startjob.acesso.core.usecase.permanencia;

import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.ParametroEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AlertarPermanenciaIntegrationTest {

    @Autowired
    private EntityManager em;
    @Autowired
    private AlertarPermanenciaUseCase useCase;
    @MockitoBean
    private AppPushNotificationUseCase push;

    private ClienteEntity cliente;
    private PedestreEntity gerente;
    private final LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Condomínio Permanência");
        cliente.setNomeUnidadeOrganizacional("perm-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        gerente = pessoa("Síndico");
        gerente.setPerfilApp(PerfilAcessoApp.GERENCIAL);
    }

    @Test
    @DisplayName("Avisa uma vez quem está dentro além do limite; ignora quem saiu, quem acabou de entrar e +24 h")
    void avisaUmaVez() {
        parametro("30");
        PedestreEntity ana = pessoa("Ana");
        acesso(ana, agora.minusMinutes(90), "ENTRADA");
        PedestreEntity bia = pessoa("Bia");
        acesso(bia, agora.minusMinutes(10), "ENTRADA");
        PedestreEntity caio = pessoa("Caio");
        acesso(caio, agora.minusHours(2), "ENTRADA");
        acesso(caio, agora.minusHours(1), "SAIDA");
        PedestreEntity davi = pessoa("Davi");
        acesso(davi, agora.minusHours(30), "ENTRADA");
        PedestreEntity eva = pessoa("Eva");
        acesso(eva, agora.minusHours(3), "ENTRADA");
        acesso(eva, agora.minusMinutes(5), "ENTRADA");
        em.flush();

        assertThat(useCase.executar(agora)).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Long>> destinos = ArgumentCaptor.forClass(List.class);
        verify(push, times(1)).enviarParaPedestres(destinos.capture(), eq("Ainda no local"),
                eq("Ana entrou e ainda não saiu"), anyMap());
        assertThat(destinos.getValue()).containsExactly(gerente.getId());

        em.flush();
        assertThat(useCase.executar(agora.plusMinutes(1))).isZero();
        verify(push, times(1)).enviarParaPedestres(any(), anyString(), anyString(), anyMap());
    }

    @Test
    @DisplayName("Sem o parâmetro, ou com zero, não avisa")
    void desligado() {
        parametro("0");
        acesso(pessoa("Ana"), agora.minusMinutes(90), "ENTRADA");
        em.flush();
        assertThat(useCase.executar(agora)).isZero();
        verify(push, times(0)).enviarParaPedestres(any(), anyString(), anyString(), any(Map.class));
    }

    private void parametro(String valor) {
        ParametroEntity p = new ParametroEntity();
        p.setCliente(cliente);
        p.setNome("minutosAlertaPermanencia");
        p.setValor(valor);
        em.persist(p);
    }

    private PedestreEntity pessoa(String nome) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setCliente(cliente);
        p.setTipo(TipoPedestre.PEDESTRE);
        p.setStatus(Status.ATIVO);
        em.persist(p);
        return p;
    }

    private void acesso(PedestreEntity p, LocalDateTime data, String sentido) {
        AcessoEntity a = new AcessoEntity();
        a.setPedestre(p);
        a.setCliente(cliente);
        a.setData(data);
        a.setSentido(sentido);
        a.setTipo("ATIVO");
        em.persist(a);
    }
}
