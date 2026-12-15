package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.MensagemEquipamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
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

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RegisterLogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    private ClienteEntity cliente;
    private String token;
    private final LocalDateTime quando = LocalDateTime.of(2026, 12, 7, 9, 30, 15);

    @BeforeEach
    void dados() {
        cliente = novoCliente("log");
        token = jwtService.generateEstacaoToken(7L, cliente.getId(), "Portaria", "portaria");
    }

    @Test
    @DisplayName("Grava o acesso do pedestre; reenvio igual não duplica nem espalha de novo")
    void gravaEReenvio() throws Exception {
        PedestreEntity ana = pedestre("Ana", TipoPedestre.PEDESTRE);
        em.flush();
        String corpo = lote(item(ana.getId(), quando, "ATIVO", "ENTRADA", false, "123"));

        enviar(corpo);
        enviar(corpo);

        List<AcessoEntity> acessos = acessos();
        assertThat(acessos).hasSize(1);
        AcessoEntity a = acessos.getFirst();
        assertThat(a.getPedestre().getId()).isEqualTo(ana.getId());
        assertThat(a.getCliente().getId()).isEqualTo(cliente.getId());
        assertThat(a.getData()).isEqualTo(quando);
        assertThat(a.getSentido()).isEqualTo("ENTRADA");
        assertThat(a.getCartaoAcessoRecebido()).isEqualTo("123");
        verify(desktopSyncGateway, times(1)).notificarAcesso(any(), any(), eq(7L));
    }

    @Test
    @DisplayName("Hora com milissegundos grava cortada no segundo; o reenvio não duplica")
    void milissegundosNaoDuplicam() throws Exception {
        PedestreEntity ana = pedestre("Ana", TipoPedestre.PEDESTRE);
        em.flush();
        String corpo = lote(item(ana.getId(), quando.plusNanos(607_000_000), "ATIVO", "ENTRADA", false, "123"));

        enviar(corpo);
        enviar(corpo);
        enviar(corpo);

        List<AcessoEntity> acessos = acessos();
        assertThat(acessos).hasSize(1);
        assertThat(acessos.getFirst().getData()).isEqualTo(quando);
        verify(desktopSyncGateway, times(1)).notificarAcesso(any(), any(), eq(7L));
    }

    @Test
    @DisplayName("Registro antigo que o MySQL arredondou para o segundo seguinte reconhece o reenvio")
    void registroAntigoArredondadoParaCima() throws Exception {
        PedestreEntity ana = pedestre("Ana", TipoPedestre.PEDESTRE);
        em.flush();
        // Como ficou gravado antes da correção: 09:30:15.607 virou 09:30:16 na coluna sem fração.
        enviar(lote(item(ana.getId(), quando.plusSeconds(1), "ATIVO", "ENTRADA", false, "123")));

        enviar(lote(item(ana.getId(), quando.plusNanos(607_000_000), "ATIVO", "ENTRADA", false, "123")));

        assertThat(acessos()).hasSize(1);
    }

    @Test
    @DisplayName("Cartão desconhecido com milissegundos também não duplica no reenvio")
    void semPedestreComMilissegundos() throws Exception {
        String corpo = lote(item(999_999_999L, quando.plusNanos(820_000_000), "NEGADO", "ENTRADA", true, "777"));
        enviar(corpo);
        enviar(corpo);

        List<AcessoEntity> acessos = acessos();
        assertThat(acessos).hasSize(1);
        assertThat(acessos.getFirst().getPedestre()).isNull();
    }

    @Test
    @DisplayName("INDEFINIDO não espalha; o giro em até 10 s completa o mesmo registro")
    void indefinidoCompletadoPeloGiro() throws Exception {
        PedestreEntity ana = pedestre("Ana", TipoPedestre.PEDESTRE);
        em.flush();
        enviar(lote(item(ana.getId(), quando, "INDEFINIDO", "ENTRADA", true, "")));
        verify(desktopSyncGateway, never()).notificarAcesso(any(), any(), any());

        enviar(lote(item(ana.getId(), quando.plusSeconds(4), "ATIVO", "SAIDA", true, "")));

        List<AcessoEntity> acessos = acessos();
        assertThat(acessos).hasSize(1);
        assertThat(acessos.getFirst().getTipo()).isEqualTo("ATIVO");
        assertThat(acessos.getFirst().getSentido()).isEqualTo("SAIDA");
        assertThat(acessos.getFirst().getData()).isEqualTo(quando.plusSeconds(4));
    }

    @Test
    @DisplayName("Saída do visitante de acesso único apaga o cartão; mensagem ativa é descontada")
    void visitanteEMensagem() throws Exception {
        PedestreEntity visitante = pedestre("Vera", TipoPedestre.VISITANTE);
        visitante.setCodigoCartaoAcesso("777");
        RegraEntity unico = new RegraEntity();
        unico.setNome("Único");
        unico.setStatus(Status.ATIVO);
        unico.setTipo(TipoRegra.ACESSO_UNICO);
        unico.setCliente(cliente);
        em.persist(unico);
        PedestreRegraEntity vinculo = new PedestreRegraEntity();
        vinculo.setPedestre(visitante);
        vinculo.setRegra(unico);
        em.persist(vinculo);
        MensagemEquipamentoEntity msg = new MensagemEquipamentoEntity();
        msg.setPedestre(visitante);
        msg.setNome("Aviso");
        msg.setMensagem("Devolva o crachá");
        msg.setStatus(Status.ATIVO);
        msg.setQuantidade(2L);
        em.persist(msg);
        em.flush();

        enviar(lote(item(visitante.getId(), quando, "ATIVO", "SAIDA", true, "777")));
        em.flush();
        em.clear();

        assertThat(em.find(PedestreEntity.class, visitante.getId()).getCodigoCartaoAcesso()).isNull();
        assertThat(em.find(MensagemEquipamentoEntity.class, msg.getId()).getQuantidade()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Cartão desconhecido grava sem pedestre uma vez; pedestre de outro cliente não é usado")
    void semPedestreEOutroCliente() throws Exception {
        ClienteEntity outro = novoCliente("outro");
        PedestreEntity alheio = new PedestreEntity();
        alheio.setNome("Alheio");
        alheio.setStatus(Status.ATIVO);
        alheio.setCliente(outro);
        em.persist(alheio);
        em.flush();

        String corpo = lote(item(alheio.getId(), quando, "NEGADO", "ENTRADA", true, "999"));
        enviar(corpo);
        enviar(corpo);

        List<AcessoEntity> acessos = acessos();
        assertThat(acessos).hasSize(1);
        assertThat(acessos.getFirst().getPedestre()).isNull();
        assertThat(acessos.getFirst().getCliente().getId()).isEqualTo(cliente.getId());
    }

    @Test
    @DisplayName("Lista vazia é 400; item sem status é ignorado; sem JWT de estação é 401")
    void validacoes() throws Exception {
        mockMvc.perform(post("/restful-services/access/registerlog").contentType(MediaType.APPLICATION_JSON)
                        .content("[]").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
        enviar("[{\"idLoggedUser\":\"7\",\"accessDate\":\"" + epoch(quando) + "\",\"status\":\"\"}]");
        assertThat(acessos()).isEmpty();
        mockMvc.perform(post("/restful-services/access/registerlog").contentType(MediaType.APPLICATION_JSON)
                        .content("[{}]"))
                .andExpect(status().isUnauthorized());
    }

    private void enviar(String corpo) throws Exception {
        mockMvc.perform(post("/restful-services/access/registerlog").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().string("See status code."));
    }

    private List<AcessoEntity> acessos() {
        em.flush();
        return em.createQuery("select a from AcessoEntity a where a.cliente.id = :c order by a.id", AcessoEntity.class)
                .setParameter("c", cliente.getId()).getResultList();
    }

    private static String lote(String... itens) {
        return "[" + String.join(",", itens) + "]";
    }

    private static String item(Long idPedestre, LocalDateTime data, String status, String sentido,
                               boolean bloquearSaida, String cartao) {
        return "{\"idLoggedUser\":\"7\",\"idPedestrian\":\"" + idPedestre + "\",\"accessDate\":\"" + epoch(data)
                + "\",\"status\":\"" + status + "\",\"location\":\"Portaria\",\"reason\":\"\",\"direction\":\""
                + sentido + "\",\"equipament\":\"INNER_1\",\"bloquearSaida\":" + bloquearSaida
                + ",\"cartaoAcessoRecebido\":\"" + cartao + "\",\"pedestreUniqueId\":\"\",\"idCliente\":\"\"}";
    }

    private static long epoch(LocalDateTime data) {
        return data.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private ClienteEntity novoCliente(String prefixo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(prefixo);
        c.setNomeUnidadeOrganizacional(prefixo + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private PedestreEntity pedestre(String nome, TipoPedestre tipo) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setStatus(Status.ATIVO);
        p.setTipo(tipo);
        p.setCliente(cliente);
        em.persist(p);
        return p;
    }
}
