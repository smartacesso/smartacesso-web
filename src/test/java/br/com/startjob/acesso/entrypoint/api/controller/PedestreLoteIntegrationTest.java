package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.DepartamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lista de pessoas: selecionar pelo filtro, alterar em lote e exportar. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PedestreLoteIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    private ClienteEntity cliente;
    private EmpresaEntity alfa;
    private EmpresaEntity beta;
    private DepartamentoEntity financeiro;
    private RegraEntity antiga;
    private RegraEntity credito;
    private PedestreEntity ana;
    private PedestreEntity bia;
    private PedestreEntity caio;
    private PedestreEntity visitante;
    private PedestreEntity deOutro;
    private String tokenAdmin;

    @BeforeEach
    void dados() {
        cliente = cliente("Condomínio Lote");
        ClienteEntity outro = cliente("Outro");
        alfa = empresa("Alfa", cliente);
        beta = empresa("Beta", cliente);
        financeiro = new DepartamentoEntity();
        financeiro.setNome("Financeiro");
        financeiro.setEmpresa(beta);
        em.persist(financeiro);
        beta.getDepartamentos().add(financeiro);
        antiga = regra("Horário comercial", TipoRegra.ACESSO_HORARIO, null);
        credito = regra("Dez créditos", TipoRegra.ACESSO_CREDITO, 10L);

        ana = pessoa("Ana", TipoPedestre.PEDESTRE, cliente, alfa);
        bia = pessoa("Bia", TipoPedestre.PEDESTRE, cliente, alfa);
        caio = pessoa("Caio", TipoPedestre.PEDESTRE, cliente, alfa);
        visitante = pessoa("Vera Visitante", TipoPedestre.VISITANTE, cliente, null);
        deOutro = pessoa("De outro cliente", TipoPedestre.PEDESTRE, outro, null);
        for (PedestreEntity p : List.of(ana, bia)) {
            PedestreRegraEntity pr = new PedestreRegraEntity();
            pr.setPedestre(p);
            pr.setRegra(antiga);
            pr.setRemovido(false);
            em.persist(pr);
        }
        UsuarioEntity admin = new UsuarioEntity();
        admin.setNome("admin");
        admin.setLogin("admin.lote." + System.nanoTime());
        admin.setSenha("HASH");
        admin.setStatus(Status.ATIVO);
        admin.setPerfil(PerfilAcesso.ADMINISTRADOR);
        admin.setCliente(cliente);
        em.persist(admin);
        em.flush();
        tokenAdmin = jwtService.generate(admin.getId(), cliente.getNomeUnidadeOrganizacional(), admin.getPerfil().name());
    }

    @Test
    @DisplayName("Troca empresa e regra dos selecionados, remove a regra antiga e pede sincronismo às estações")
    void trocaEmpresaERegra() throws Exception {
        LocalDateTime antes = LocalDateTime.now().minusSeconds(1);
        String corpo = """
                {"tipo":"PEDESTRE","ids":[%d,%d,%d],
                 "trocarEmpresa":true,"idEmpresa":%d,"idDepartamento":%d,
                 "regra":{"idRegra":%d}}
                """.formatted(ana.getId(), bia.getId(), deOutro.getId(), beta.getId(), financeiro.getId(), credito.getId());
        mockMvc.perform(post("/api/v1/pedestres/lote").header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alterados").value(2));

        em.flush();
        em.clear();
        PedestreEntity anaDepois = em.find(PedestreEntity.class, ana.getId());
        assertThat(anaDepois.getEmpresa().getId()).isEqualTo(beta.getId());
        assertThat(anaDepois.getDepartamento().getId()).isEqualTo(financeiro.getId());
        assertThat(anaDepois.getDataAlteracao()).isAfter(antes);
        List<PedestreRegraEntity> regras = em.createQuery(
                        "select pr from PedestreRegraEntity pr where pr.pedestre.id = :p order by pr.id", PedestreRegraEntity.class)
                .setParameter("p", ana.getId()).getResultList();
        assertThat(regras).hasSize(2);
        assertThat(regras.get(0).getRemovido()).isTrue();
        assertThat(regras.get(0).getDataRemovido()).isNotNull();
        assertThat(regras.get(1).getRegra().getId()).isEqualTo(credito.getId());
        assertThat(regras.get(1).getQtdeDeCreditos()).isEqualTo(10L);
        assertThat(regras.get(1).getQtdeTotalDeCreditos()).isEqualTo(10L);
        assertThat(em.find(PedestreEntity.class, caio.getId()).getEmpresa().getId()).isEqualTo(alfa.getId());
        assertThat(em.find(PedestreEntity.class, deOutro.getId()).getEmpresa()).isNull();
        verify(desktopSyncGateway).notificarSyncImediato(cliente.getId());
    }

    @Test
    @DisplayName("Inativa visitantes; empresa e regra em visitantes e departamento de outra empresa são recusados")
    void validacoes() throws Exception {
        mockMvc.perform(post("/api/v1/pedestres/lote").header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"VISITANTE\",\"ids\":[%d,%d],\"status\":\"INATIVO\"}"
                                .formatted(visitante.getId(), ana.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alterados").value(1));
        em.flush();
        em.clear();
        assertThat(em.find(PedestreEntity.class, visitante.getId()).getStatus()).isEqualTo(Status.INATIVO);
        assertThat(em.find(PedestreEntity.class, ana.getId()).getStatus()).isEqualTo(Status.ATIVO);

        mockMvc.perform(post("/api/v1/pedestres/lote").header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"VISITANTE\",\"ids\":[%d],\"regra\":{\"idRegra\":%d}}"
                                .formatted(visitante.getId(), credito.getId())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/pedestres/lote").header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"PEDESTRE\",\"ids\":[%d],\"trocarEmpresa\":true,\"idEmpresa\":%d,\"idDepartamento\":%d}"
                                .formatted(ana.getId(), alfa.getId(), financeiro.getId())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/pedestres/lote").header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"PEDESTRE\",\"ids\":[%d]}".formatted(ana.getId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Sem permissão de alteração em massa, o lote é recusado e nada muda")
    void semPermissao() throws Exception {
        UsuarioEntity porteiro = new UsuarioEntity();
        porteiro.setNome("porteiro");
        porteiro.setLogin("porteiro.lote." + System.nanoTime());
        porteiro.setSenha("HASH");
        porteiro.setStatus(Status.ATIVO);
        porteiro.setPerfil(PerfilAcesso.PORTEIRO);
        porteiro.setCliente(cliente);
        em.persist(porteiro);
        String token = jwtService.generate(porteiro.getId(), cliente.getNomeUnidadeOrganizacional(), "PORTEIRO");
        mockMvc.perform(post("/api/v1/pedestres/lote").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"VISITANTE\",\"ids\":[%d],\"status\":\"INATIVO\"}".formatted(visitante.getId())))
                .andExpect(status().isBadRequest());
        verify(desktopSyncGateway, never()).notificarSyncImediato(cliente.getId());
    }

    @Test
    @DisplayName("Ids do filtro inteiro e exportação CSV sem dados sensíveis")
    void idsEExportacao() throws Exception {
        mockMvc.perform(get("/api/v1/pedestres/ids").param("tipo", "PEDESTRE").param("idEmpresa", String.valueOf(alfa.getId()))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.ids", hasSize(3)))
                .andExpect(jsonPath("$.limite").value(5000));

        byte[] csv = mockMvc.perform(get("/api/v1/pedestres/exportar").param("tipo", "PEDESTRE")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        String texto = new String(csv, StandardCharsets.UTF_8);
        assertThat(texto).startsWith("﻿Matrícula;Nome;");
        assertThat(texto).contains("\"Ana\"", "\"Bia\"", "\"Caio\"", "\"Horário comercial\"");
        assertThat(texto).doesNotContain("Vera Visitante", "De outro cliente", "CPF");
    }

    private ClienteEntity cliente(String nome) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(nome);
        c.setNomeUnidadeOrganizacional("lote-" + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private EmpresaEntity empresa(String nome, ClienteEntity dono) {
        EmpresaEntity e = new EmpresaEntity();
        e.setNome(nome);
        e.setStatus(Status.ATIVO);
        e.setCliente(dono);
        em.persist(e);
        return e;
    }

    private RegraEntity regra(String nome, TipoRegra tipo, Long creditos) {
        RegraEntity r = new RegraEntity();
        r.setNome(nome);
        r.setTipo(tipo);
        r.setTipoPedestre(TipoPedestre.PEDESTRE);
        r.setStatus(Status.ATIVO);
        r.setQtdeDeCreditos(creditos);
        r.setCliente(cliente);
        em.persist(r);
        return r;
    }

    private PedestreEntity pessoa(String nome, TipoPedestre tipo, ClienteEntity dono, EmpresaEntity empresa) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setTipo(tipo);
        p.setStatus(Status.ATIVO);
        p.setCliente(dono);
        p.setEmpresa(empresa);
        em.persist(p);
        return p;
    }
}
