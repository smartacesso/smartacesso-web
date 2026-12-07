package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UploadVisitantesIntegrationTest {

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

    @BeforeEach
    void dados() {
        cliente = novoCliente("up");
        token = jwtService.generateEstacaoToken(9L, cliente.getId(), "Portaria", "portaria");
    }

    @Test
    @DisplayName("Visitante novo ganha ACESSO_UNICO_VISITANTE e unique id da portaria; o acesso junto é gravado")
    void visitanteNovo() throws Exception {
        String uuid = UUID.randomUUID().toString();
        enviar("[" + visitante("Vera", "", uuid, "1700000000001", "\"acessos\":[{\"dataAcesso\":\"07/12/2026 09:30:15:15\","
                + "\"statusAcesso\":\"ATIVO\",\"direcao\":\"ENTRADA\",\"equipamento\":\"INNER_1\"}]") + "]")
                .andExpect(jsonPath("$.processados").value(1))
                .andExpect(jsonPath("$.erros").value(0));

        PedestreEntity v = porUniqueId(uuid);
        assertThat(v.getNome()).isEqualTo("Vera");
        assertThat(v.getTipo()).isEqualTo(TipoPedestre.VISITANTE);
        assertThat(v.getIdTemp()).isEqualTo(1700000000001L);
        assertThat(v.getRegras()).hasSize(1);
        assertThat(v.getRegras().getFirst().getRegra().getNome()).isEqualTo("ACESSO_UNICO_VISITANTE");
        assertThat(v.getRegras().getFirst().getQtdeDeCreditos()).isEqualTo(1L);
        List<AcessoEntity> acessos = em.createQuery("select a from AcessoEntity a where a.pedestre.id = :p",
                AcessoEntity.class).setParameter("p", v.getId()).getResultList();
        assertThat(acessos).hasSize(1);
        assertThat(acessos.getFirst().getSentido()).isEqualTo("ENTRADA");
        verify(desktopSyncGateway, atLeastOnce()).espalharCadastroDaEstacao(any(), anyBoolean(), eq(9L), eq(false));
    }

    @Test
    @DisplayName("Reenvio pelo unique id atualiza; mesmo idTemp não duplica; lote de consumo desconta uma vez")
    void atualizacaoELote() throws Exception {
        String uuid = UUID.randomUUID().toString();
        enviar("[" + visitante("Vera", "", uuid, "1700000000002", "\"acessos\":[]") + "]");
        PedestreEntity v = porUniqueId(uuid);
        PedestreRegraEntity vinculo = v.getRegras().getFirst();
        vinculo.setQtdeDeCreditos(5L);
        em.flush();

        String regras = "\"pedestresRegras\":[{\"idPedestreRegra\":\"" + vinculo.getId() + "\",\"idRegraPR\":\""
                + vinculo.getRegra().getId() + "\",\"removido\":\"false\",\"qtdeDeCreditosPR\":\"4\","
                + "\"loteConsumoPR\":\"lote-1\",\"consumosCreditoPR\":\"2\"}],\"acessos\":[]";
        enviar("[" + visitante("Vera Lúcia", "", uuid, "1700000000002", regras) + "]");
        enviar("[" + visitante("Vera Lúcia", "", uuid, "1700000000002", regras) + "]");
        em.flush();
        em.clear();

        List<PedestreEntity> todos = em.createQuery("select p from PedestreEntity p where p.cliente.id = :c",
                PedestreEntity.class).setParameter("c", cliente.getId()).getResultList();
        assertThat(todos).hasSize(1);
        assertThat(todos.getFirst().getNome()).isEqualTo("Vera Lúcia");
        PedestreRegraEntity depois = em.find(PedestreRegraEntity.class, vinculo.getId());
        assertThat(depois.getQtdeDeCreditos()).isEqualTo(3L);
        assertThat(depois.getUltimoLoteConsumo()).isEqualTo("lote-1");
    }

    @Test
    @DisplayName("Id de pedestre de outro cliente ou de outra pessoa é recusado sem gravar")
    void identidade() throws Exception {
        PedestreEntity alheio = pedestre(novoCliente("outro"), "Alheio", null);
        PedestreEntity ana = pedestre(cliente, "Ana Souza", UUID.randomUUID());
        ana.setCpf("11122233344");
        em.flush();

        enviar("[" + visitante("Invasor", String.valueOf(alheio.getId()), "", "", "\"acessos\":[]") + "]")
                .andExpect(jsonPath("$.erros").value(1));
        enviar("[" + visitante("Outra Pessoa", String.valueOf(ana.getId()), UUID.randomUUID().toString(), "",
                "\"acessos\":[]") + "]")
                .andExpect(jsonPath("$.erros").value(1));
        em.flush();
        em.clear();
        assertThat(em.find(PedestreEntity.class, alheio.getId()).getNome()).isEqualTo("Alheio");
        assertThat(em.find(PedestreEntity.class, ana.getId()).getNome()).isEqualTo("Ana Souza");
    }

    @Test
    @DisplayName("Corpo vazio, lista vazia e item sem nome")
    void validacoes() throws Exception {
        mockMvc.perform(post("/restful-services/access/uploadVisitantes").contentType(MediaType.APPLICATION_JSON)
                        .content("[]").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("Lista vazia"));
        enviar("[{\"nome\":\"\"}]").andExpect(jsonPath("$.ignorados").value(1));
    }

    private org.springframework.test.web.servlet.ResultActions enviar(String corpo) throws Exception {
        return mockMvc.perform(post("/restful-services/access/uploadVisitantes").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("finalizado"));
    }

    private String visitante(String nome, String id, String uniqueId, String idTemp, String extra) {
        return "{\"id\":\"" + id + "\",\"idCliente\":\"" + cliente.getId() + "\",\"idTemp\":\"" + idTemp
                + "\",\"uniqueId\":\"" + uniqueId + "\",\"nome\":\"" + nome + "\",\"email\":\"\",\"cpf\":\"\","
                + "\"rg\":\"\",\"telefone\":\"\",\"celular\":\"\",\"observacoes\":\"\",\"foto\":\"\","
                + "\"tipo\":\"VISITANTE\",\"status\":\"ATIVO\",\"matricula\":\"\",\"numeroCartao\":\"555\","
                + "\"sempreLiberado\":\"false\",\"habilitarTeclado\":\"false\",\"enviaSmsAoPassarNaCatraca\":\"false\","
                + "\"pedestresRegras\":[],\"documentos\":[],\"mensagens\":[],\"biometrias\":[]," + extra + "}";
    }

    private PedestreEntity porUniqueId(String uuid) {
        em.flush();
        em.clear();
        return em.createQuery("select p from PedestreEntity p left join fetch p.regras where p.uniqueId = :u",
                PedestreEntity.class).setParameter("u", UUID.fromString(uuid)).getSingleResult();
    }

    private ClienteEntity novoCliente(String prefixo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(prefixo);
        c.setNomeUnidadeOrganizacional(prefixo + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private PedestreEntity pedestre(ClienteEntity c, String nome, UUID uniqueId) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setStatus(Status.ATIVO);
        p.setTipo(TipoPedestre.PEDESTRE);
        p.setCliente(c);
        p.setUniqueId(uniqueId);
        em.persist(p);
        return p;
    }

}
