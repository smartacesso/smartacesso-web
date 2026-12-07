package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Dedo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.dataprovider.entity.BiometriaEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EquipamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.HorarioEntity;
import br.com.startjob.acesso.dataprovider.entity.MensagemEquipamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEquipamentoEntity;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SincronismoPedestresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;

    private ClienteEntity cliente;
    private String token;

    @BeforeEach
    void dados() {
        cliente = novoCliente("ped");
        token = jwtService.generateEstacaoToken(1L, cliente.getId(), "Portaria", "portaria");
    }

    @Test
    @DisplayName("Pedestre completo no formato do PedestrianAccessTO: regra, horários, digital, equipamento, mensagem")
    void pedestreCompleto() throws Exception {
        PedestreEntity ana = pedestre(cliente, "Ana", TipoPedestre.PEDESTRE);
        ana.setDataNascimento(LocalDate.of(1990, 5, 1));
        ana.setCodigoCartaoAcesso("123");
        ana.setAcessoLivre(true);

        RegraEntity regra = new RegraEntity();
        regra.setNome("Comercial");
        regra.setStatus(Status.ATIVO);
        regra.setTipo(TipoRegra.ACESSO_HORARIO);
        regra.setCliente(cliente);
        em.persist(regra);
        HorarioEntity h = new HorarioEntity();
        h.setNome("Manhã");
        h.setStatus(Status.ATIVO);
        h.setRegra(regra);
        h.setDiasSemana("23456");
        h.setHorarioInicio(LocalDateTime.of(1970, 1, 1, 8, 0));
        h.setHorarioFim(LocalDateTime.of(1970, 1, 1, 18, 30));
        em.persist(h);

        PedestreRegraEntity vinculo = new PedestreRegraEntity();
        vinculo.setPedestre(ana);
        vinculo.setRegra(regra);
        vinculo.setQtdeDeCreditos(3L);
        vinculo.setDataInicioPeriodo(LocalDate.of(2026, 1, 1));
        em.persist(vinculo);
        PedestreRegraEntity vencido = new PedestreRegraEntity();
        vencido.setPedestre(ana);
        vencido.setRegra(regra);
        vencido.setValidade(LocalDate.of(2020, 1, 1));
        em.persist(vencido);

        BiometriaEntity digital = new BiometriaEntity();
        digital.setPedestre(ana);
        digital.setDedo(Dedo.RIGHT_INDEX);
        digital.setTemplate(new byte[]{1, 2, 3});
        em.persist(digital);

        EquipamentoEntity catraca = new EquipamentoEntity();
        catraca.setNome("Catraca 1");
        catraca.setIdentificador("INNER_1;192.168.0.10");
        catraca.setCliente(cliente);
        em.persist(catraca);
        PedestreEquipamentoEntity pe = new PedestreEquipamentoEntity();
        pe.setPedestre(ana);
        pe.setEquipamento(catraca);
        em.persist(pe);

        MensagemEquipamentoEntity msg = new MensagemEquipamentoEntity();
        msg.setPedestre(ana);
        msg.setNome("Aviso");
        msg.setMensagem("Procure a portaria");
        msg.setStatus(Status.ATIVO);
        msg.setQuantidade(2L);
        em.persist(msg);
        em.flush();

        mockMvc.perform(get("/restful-services/access/request").param("client", id()).param("lastsync", "0")
                        .param("version", "3.10").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(ana.getId()))
                .andExpect(jsonPath("$[0].name").value("Ana"))
                .andExpect(jsonPath("$[0].cardNumber").value("123"))
                .andExpect(jsonPath("$[0].tipo").value("PEDESTRE"))
                .andExpect(jsonPath("$[0].dataNascimento").value(DatasLegado.instante(LocalDate.of(1990, 5, 1).atStartOfDay())))
                .andExpect(jsonPath("$[0].senha").isEmpty())
                .andExpect(jsonPath("$[0].templates[0]").value(Base64.getEncoder().encodeToString(new byte[]{1, 2, 3})))
                .andExpect(jsonPath("$[0].idRegra").value(vinculo.getId()))
                .andExpect(jsonPath("$[0].quantidadeCreditos").value(3))
                .andExpect(jsonPath("$[0].dataInicioPeriodo").value(DatasLegado.instante(LocalDate.of(2026, 1, 1).atStartOfDay())))
                .andExpect(jsonPath("$[0].pedestreRegras", hasSize(1)))
                .andExpect(jsonPath("$[0].pedestreRegras[0].idRegra").value(regra.getId()))
                .andExpect(jsonPath("$[0].horariosPermitidos[0].inicio").value("08:00"))
                .andExpect(jsonPath("$[0].horariosPermitidos[0].fim").value("18:30"))
                .andExpect(jsonPath("$[0].horariosPermitidos[0].diasPermitidos").value("23456"))
                .andExpect(jsonPath("$[0].equipamentos[0].idEquipamento").value("INNER_1"))
                .andExpect(jsonPath("$[0].equipamentos[0].nomeEquipamento").value("Catraca 1"))
                .andExpect(jsonPath("$[0].mensagens[0].mensagem").value("Procure a portaria"))
                .andExpect(jsonPath("$[0].mensagens[0].quantidade").value(2))
                .andExpect(jsonPath("$[0].acessoLivre").value(true))
                .andExpect(jsonPath("$[0].agendamentoLiberado").value(true))
                .andExpect(jsonPath("$[0].responsaveis", hasSize(0)));
    }

    @Test
    @DisplayName("Paginação por afterId/limit, filtro de tipo e isolamento por cliente")
    void paginacao() throws Exception {
        PedestreEntity a = pedestre(cliente, "A", TipoPedestre.PEDESTRE);
        PedestreEntity b = pedestre(cliente, "B", TipoPedestre.VISITANTE);
        PedestreEntity c = pedestre(cliente, "C", TipoPedestre.PEDESTRE);
        pedestre(novoCliente("outro"), "X", TipoPedestre.PEDESTRE);
        em.flush();

        mockMvc.perform(get("/restful-services/access/request").param("client", id()).param("lastsync", "0")
                        .param("version", "3.10").param("afterId", "0").param("limit", "2")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(a.getId()))
                .andExpect(jsonPath("$[1].id").value(b.getId()));
        mockMvc.perform(get("/restful-services/access/request").param("client", id()).param("lastsync", "0")
                        .param("version", "3.10").param("afterId", String.valueOf(b.getId())).param("limit", "2")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(c.getId()));
        mockMvc.perform(get("/restful-services/access/request").param("client", id()).param("lastsync", "0")
                        .param("version", "3.10").param("tipo", "VISITANTE")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("B"));
    }

    @Test
    @DisplayName("Sem client é 400; sem version é 500 com erro; client de outro cliente é 403")
    void erros() throws Exception {
        mockMvc.perform(get("/restful-services/access/request").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/restful-services/access/request").param("client", id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.erro").isString());
        mockMvc.perform(get("/restful-services/access/request").param("client", "999999").param("version", "3.10")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    private String id() {
        return String.valueOf(cliente.getId());
    }

    private ClienteEntity novoCliente(String prefixo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(prefixo);
        c.setNomeUnidadeOrganizacional(prefixo + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private PedestreEntity pedestre(ClienteEntity c, String nome, TipoPedestre tipo) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setStatus(Status.ATIVO);
        p.setTipo(tipo);
        p.setCliente(c);
        em.persist(p);
        return p;
    }
}
