package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoSaudeEntity;
import br.com.startjob.acesso.dataprovider.entity.HistoricoCotaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.SolicitacaoLiberacaoEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Painel e relatório de acessos sobre TB_ACESSO, com o relógio parado numa quarta-feira 15:30.
 *
 * <p>Hoje (11/03) o cliente tem 8 acessos: 6 liberados (um deles liberação manual), 1 negado e 1
 * que não girou. Na quarta anterior (04/03) teve 2, um antes e um depois das 15:30.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PainelERelatorioAcessoIntegrationTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 3, 11, 15, 30);

    @TestConfiguration
    static class RelogioParado {
        @Bean
        @Primary
        Clock relogioParado() {
            ZoneId zona = ZoneId.systemDefault();
            return Clock.fixed(AGORA.atZone(zona).toInstant(), zona);
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;

    private ClienteEntity cliente;
    private String tokenAdmin;
    private String tokenSemRelatorio;

    @BeforeEach
    void dados() {
        cliente = cliente("Condomínio Painel");
        ClienteEntity outro = cliente("Outro condomínio");

        EmpresaEntity alfa = new EmpresaEntity();
        alfa.setNome("Alfa");
        alfa.setStatus(Status.ATIVO);
        alfa.setCliente(cliente);
        em.persist(alfa);

        PedestreEntity ana = pessoa("Ana Pedestre", TipoPedestre.PEDESTRE, cliente, alfa);
        PedestreEntity vitor = pessoa("Vitor Visitante", TipoPedestre.VISITANTE, cliente, null);
        PedestreEntity deOutro = pessoa("Pessoa de outro cliente", TipoPedestre.PEDESTRE, outro, null);

        // Hoje
        acesso(ana, "07:55", "ENTRADA", "INATIVO", "Catraca 1", "Fora do horário");
        acesso(ana, "08:10", "ENTRADA", "ATIVO", "Catraca 1", null);
        acesso(vitor, "09:00", "ENTRADA", "ATIVO", "Catraca 2", null);
        acesso(vitor, "10:00", "SAIDA", "ATIVO", "Catraca 2", null);
        acesso(null, "11:00", "ENTRADA", "ATIVO", "Catraca 2", "Entregador");
        acesso(ana, "12:00", "SAIDA", "ATIVO", "Catraca 1", null);
        acesso(ana, "13:00", "ENTRADA", "ATIVO", "Catraca 1", null);
        acesso(ana, "14:00", "ENTRADA", "INDEFINIDO", "Catraca 1", null);
        // Outro cliente, mesmo dia: não pode aparecer
        AcessoEntity alheio = novo(deOutro, AGORA.toLocalDate().atTime(9, 0), "ENTRADA", "ATIVO", "Catraca X", null);
        alheio.setCliente(outro);
        em.persist(alheio);
        // Quarta anterior: um antes e um depois do horário de agora
        em.persist(novo(ana, LocalDateTime.of(2026, 3, 4, 8, 0), "ENTRADA", "ATIVO", "Catraca 1", null));
        em.persist(novo(ana, LocalDateTime.of(2026, 3, 4, 17, 0), "SAIDA", "ATIVO", "Catraca 1", null));
        em.flush();

        tokenAdmin = token(usuario("admin.painel", PerfilAcesso.ADMINISTRADOR));
        tokenSemRelatorio = token(usuario("responsavel.painel", PerfilAcesso.RESPONSAVEL));
    }

    @Test
    @DisplayName("Painel do dia: indicadores, comparação até o mesmo horário, quem está dentro e por hora")
    void painelDoDia() throws Exception {
        mockMvc.perform(get("/api/v1/painel").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("2026-03-11"))
                .andExpect(jsonPath("$.semanasComparadas").value(4))
                .andExpect(jsonPath("$.acessos.valor").value(8))
                // Na quarta anterior, só 1 acesso até 15:30 (o das 17:00 fica de fora): 1 / 4 semanas
                .andExpect(jsonPath("$.acessos.media").value(0.3))
                .andExpect(jsonPath("$.liberados.valor").value(6))
                .andExpect(jsonPath("$.negados.valor").value(1))
                .andExpect(jsonPath("$.naoGirou.valor").value(1))
                .andExpect(jsonPath("$.pessoas.valor").value(2))
                .andExpect(jsonPath("$.visitantes.valor").value(1))
                .andExpect(jsonPath("$.liberacoesManuais.valor").value(1))
                .andExpect(jsonPath("$.dentroAgora").value(1))
                .andExpect(jsonPath("$.porHora", hasSize(24)))
                .andExpect(jsonPath("$.porHora[7].negados").value(1))
                .andExpect(jsonPath("$.porHora[8].liberados").value(1))
                .andExpect(jsonPath("$.porHora[8].mediaSemanas").value(0.3))
                .andExpect(jsonPath("$.porHora[17].mediaSemanas").value(0.3))
                .andExpect(jsonPath("$.porHora[14].liberados").value(1))
                .andExpect(jsonPath("$.porEquipamento[0].chave").value("Catraca 1"))
                .andExpect(jsonPath("$.porEquipamento[0].total").value(5))
                .andExpect(jsonPath("$.porEquipamento[1].chave").value("Catraca 2"))
                .andExpect(jsonPath("$.porEquipamento", hasSize(2)))
                .andExpect(jsonPath("$.motivosNegacao[0].chave").value("Fora do horário"))
                .andExpect(jsonPath("$.ultimos", hasSize(8)))
                .andExpect(jsonPath("$.ultimos[0].tipo").value("INDEFINIDO"))
                .andExpect(jsonPath("$.ultimos[3].origem").value("LIBERACAO_MANUAL"))
                .andExpect(jsonPath("$.ultimoRegistroRecebido").isNotEmpty());
    }

    @Test
    @DisplayName("Painel de um dia passado: sem 'dentro agora' e média do dia inteiro")
    void painelDeDiaPassado() throws Exception {
        mockMvc.perform(get("/api/v1/painel").param("data", "2026-03-04")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acessos.valor").value(2))
                .andExpect(jsonPath("$.dentroAgora").value(nullValue()));

        mockMvc.perform(get("/api/v1/painel").param("data", "2026-03-12")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Relatório de um dia vem por hora, com filtros e comparação com o dia anterior")
    void relatorioDeUmDia() throws Exception {
        mockMvc.perform(get("/api/v1/relatorios/acessos/serie")
                        .param("de", "2026-03-11").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agrupamento").value("HORA"))
                .andExpect(jsonPath("$.total").value(8))
                .andExpect(jsonPath("$.liberados").value(6))
                .andExpect(jsonPath("$.pessoas").value(2))
                .andExpect(jsonPath("$.pontos", hasSize(24)))
                .andExpect(jsonPath("$.totalPeriodoAnterior").value(0));

        mockMvc.perform(get("/api/v1/relatorios/acessos")
                        .param("de", "2026-03-11").param("ate", "2026-03-11").param("origem", "VISITANTE")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].nome").value("Vitor Visitante"))
                .andExpect(jsonPath("$.content[0].sentido").value("SAIDA"));

        mockMvc.perform(get("/api/v1/relatorios/acessos")
                        .param("de", "2026-03-11").param("ate", "2026-03-11")
                        .param("tipo", "INATIVO").param("empresaId", "")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].empresa").value("Alfa"))
                .andExpect(jsonPath("$.content[0].razao").value("Fora do horário"));

        mockMvc.perform(get("/api/v1/relatorios/acessos")
                        .param("de", "2026-03-11").param("ate", "2026-03-11").param("nome", "ana")
                        .param("size", "2")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.content", hasSize(2)));

        // Parte do meio do nome, maiúsculas: acha a pessoa no cadastro e só as passagens dela.
        mockMvc.perform(get("/api/v1/relatorios/acessos/serie")
                        .param("de", "2026-03-01").param("ate", "2026-03-11").param("nome", "A PEDES")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(7))
                .andExpect(jsonPath("$.pessoas").value(1));

        // Ninguém com esse nome, e pessoa de outro cliente: nada.
        for (String nome : new String[] {"Zuleica", "outro cliente"}) {
            mockMvc.perform(get("/api/v1/relatorios/acessos")
                            .param("de", "2026-03-01").param("ate", "2026-03-11").param("nome", nome)
                            .header("Authorization", "Bearer " + tokenAdmin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0));
        }
    }

    @Test
    @DisplayName("Relatório de vários dias vem por dia, com os dias sem acesso preenchidos")
    void relatorioDeVariosDias() throws Exception {
        mockMvc.perform(get("/api/v1/relatorios/acessos/serie")
                        .param("de", "2026-03-01").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agrupamento").value("DIA"))
                .andExpect(jsonPath("$.total").value(10))
                .andExpect(jsonPath("$.pontos", hasSize(11)))
                .andExpect(jsonPath("$.pontos[3].chave").value("2026-03-04"))
                .andExpect(jsonPath("$.pontos[3].total").value(2))
                .andExpect(jsonPath("$.pontos[10].total").value(8));

        mockMvc.perform(get("/api/v1/relatorios/acessos/equipamentos")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    @DisplayName("Exportação com mais de um lote: cada passagem sai uma vez, mesmo com várias no mesmo segundo")
    void exportaVariosLotes() throws Exception {
        PedestreEntity bia = pessoa("Bia Lote", TipoPedestre.PEDESTRE, cliente, null);
        LocalDateTime base = LocalDateTime.of(2026, 3, 12, 8, 0);
        int quantidade = 4_500; // lotes de 2.000: dois cheios e um pela metade
        for (int i = 0; i < quantidade; i++) {
            // três passagens por segundo: o desempate pelo id não pode perder nem repetir linha entre lotes
            em.persist(novo(bia, base.plusSeconds(i / 3), "ENTRADA", "ATIVO", "Catraca 1", "n" + i));
        }
        em.flush();

        byte[] corpo = mockMvc.perform(get("/api/v1/relatorios/acessos/exportar")
                        .param("de", "2026-03-12").param("ate", "2026-03-12")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        String[] linhas = new String(corpo, StandardCharsets.UTF_8).split("\r\n");

        assertThat(linhas).hasSize(quantidade + 1);
        assertThat(java.util.Arrays.stream(linhas).skip(1).distinct().count()).isEqualTo(quantidade);
        assertThat(linhas[1]).startsWith("12/03/2026 08:24:59;Bia Lote");
        assertThat(linhas[quantidade]).startsWith("12/03/2026 08:00:00;Bia Lote");
    }

    @Test
    @DisplayName("Exportação em CSV com BOM, uma linha por acesso e liberação manual identificada")
    void exportaCsv() throws Exception {
        byte[] corpo = mockMvc.perform(get("/api/v1/relatorios/acessos/exportar")
                        .param("de", "2026-03-11").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        String csv = new String(corpo, StandardCharsets.UTF_8);

        assertThat(csv).startsWith("﻿Data;Pessoa;");
        assertThat(csv.split("\r\n")).hasSize(9);
        assertThat(csv).contains("11/03/2026 11:00:00;(liberação manual);Liberação manual");
        assertThat(csv).contains("Negado;Fora do horário");
        assertThat(csv).doesNotContain("outro cliente");
    }

    @Test
    @DisplayName("Portaria ao vivo: dentro agora, entrada sem saída há mais de 24 h, negados e não girou")
    void portariaAoVivo() throws Exception {
        PedestreEntity sergio = pessoa("Sergio Sem Saida", TipoPedestre.PEDESTRE, cliente, null);
        PedestreEntity antigo = pessoa("Entrada Muito Antiga", TipoPedestre.PEDESTRE, cliente, null);
        em.persist(novo(sergio, LocalDateTime.of(2026, 3, 9, 10, 0), "ENTRADA", "ATIVO", "Catraca 1", null));
        em.persist(novo(antigo, LocalDateTime.of(2026, 3, 2, 10, 0), "ENTRADA", "ATIVO", "Catraca 1", null));
        em.flush();

        mockMvc.perform(get("/api/v1/portaria").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dentroTotal").value(1))
                .andExpect(jsonPath("$.dentro[0].nome").value("Ana Pedestre"))
                .andExpect(jsonPath("$.dentro[0].origem").value("PEDESTRE"))
                .andExpect(jsonPath("$.dentro[0].empresa").value("Alfa"))
                .andExpect(jsonPath("$.dentro[0].entrada").value("2026-03-11T13:00:00"))
                .andExpect(jsonPath("$.dentro[0].minutos").value(150))
                .andExpect(jsonPath("$.visitantesDentro").value(0))
                .andExpect(jsonPath("$.semSaidaTotal").value(1))
                .andExpect(jsonPath("$.semSaida[0].nome").value("Sergio Sem Saida"))
                .andExpect(jsonPath("$.diasSemSaida").value(7))
                .andExpect(jsonPath("$.negadosHoje").value(1))
                .andExpect(jsonPath("$.motivosNegacao[0].chave").value("Fora do horário"))
                .andExpect(jsonPath("$.ultimasNegacoes", hasSize(1)))
                .andExpect(jsonPath("$.naoGirou").value(1))
                .andExpect(jsonPath("$.ultimosNaoGirou[0].nome").value("Ana Pedestre"));

        String tokenPorteiro = token(usuario("porteiro.painel", PerfilAcesso.PORTEIRO));
        mockMvc.perform(get("/api/v1/portaria").header("Authorization", "Bearer " + tokenPorteiro))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/relatorios/ocupacao").header("Authorization", "Bearer " + tokenPorteiro))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Ocupação: pessoas dentro por hora, pico, permanência e média da quarta anterior")
    void ocupacaoDoDia() throws Exception {
        mockMvc.perform(get("/api/v1/relatorios/ocupacao").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("2026-03-11"))
                .andExpect(jsonPath("$.horas", hasSize(24)))
                .andExpect(jsonPath("$.horas[7].presentes").value(0))
                .andExpect(jsonPath("$.horas[8].presentes").value(1))
                .andExpect(jsonPath("$.horas[9].presentes").value(2))
                .andExpect(jsonPath("$.horas[10].presentes").value(2))
                .andExpect(jsonPath("$.horas[10].saidas").value(1))
                .andExpect(jsonPath("$.horas[11].presentes").value(1))
                .andExpect(jsonPath("$.horas[13].entradas").value(1))
                .andExpect(jsonPath("$.horas[15].presentes").value(1))
                .andExpect(jsonPath("$.horas[16].presentes").value(nullValue()))
                .andExpect(jsonPath("$.horas[9].mediaSemanas").value(0.3))
                .andExpect(jsonPath("$.horas[20].mediaSemanas").value(0.0))
                .andExpect(jsonPath("$.pico").value(2))
                .andExpect(jsonPath("$.horarioPico").value("2026-03-11T09:00:00"))
                .andExpect(jsonPath("$.mediaPicoSemanas").value(0.3))
                .andExpect(jsonPath("$.pessoas").value(2))
                .andExpect(jsonPath("$.entradas").value(3))
                .andExpect(jsonPath("$.saidas").value(2))
                .andExpect(jsonPath("$.permanenciaMedia").value(145))
                .andExpect(jsonPath("$.dentroNoFim").value(1));

        mockMvc.perform(get("/api/v1/relatorios/ocupacao").param("origem", "VISITANTE")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pico").value(1))
                .andExpect(jsonPath("$.pessoas").value(1))
                .andExpect(jsonPath("$.dentroNoFim").value(0));

        mockMvc.perform(get("/api/v1/relatorios/ocupacao").param("data", "2026-03-04")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.horas[17].presentes").value(1))
                .andExpect(jsonPath("$.horas[18].presentes").value(0))
                .andExpect(jsonPath("$.permanenciaMedia").value(540));
    }

    @Test
    @DisplayName("Sem permissão de relatório, painel e relatório respondem 400; período inválido também")
    void semPermissaoEPeriodoInvalido() throws Exception {
        mockMvc.perform(get("/api/v1/painel").header("Authorization", "Bearer " + tokenSemRelatorio))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/relatorios/acessos")
                        .param("de", "2026-03-11").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenSemRelatorio))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/relatorios/acessos")
                        .param("de", "2024-01-01").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/relatorios/acessos")
                        .param("de", "2026-03-11").param("ate", "2026-03-10")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/painel"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Negações: taxa, motivos, equipamento, quem mais foi negado e cartão desconhecido")
    void negacoes() throws Exception {
        PedestreEntity ana = em.createQuery("select p from PedestreEntity p where p.nome = 'Ana Pedestre'",
                PedestreEntity.class).getSingleResult();
        acesso(ana, "09:30", "ENTRADA", "INATIVO", "Catraca 1", "Fora do horário");
        acesso(ana, "09:40", "ENTRADA", "INATIVO", "Catraca 2", "Sem crédito");
        for (String hora : new String[]{"10:30", "10:31"}) {
            AcessoEntity desconhecido = novo(null, AGORA.toLocalDate().atTime(10, Integer.parseInt(hora.substring(3))),
                    "ENTRADA", "INATIVO", "Catraca 2", "Cartão não cadastrado");
            desconhecido.setCartaoAcessoRecebido("999");
            em.persist(desconhecido);
        }
        em.persist(novo(ana, LocalDateTime.of(2026, 3, 10, 8, 0), "ENTRADA", "INATIVO", "Catraca 1", "Fora do horário"));
        em.flush();

        mockMvc.perform(get("/api/v1/relatorios/negacoes").param("de", "2026-03-11").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agrupamento").value("HORA"))
                .andExpect(jsonPath("$.negados").value(5))
                .andExpect(jsonPath("$.tentativas").value(12))
                .andExpect(jsonPath("$.pessoas").value(1))
                .andExpect(jsonPath("$.negadosPeriodoAnterior").value(1))
                .andExpect(jsonPath("$.pontos", hasSize(24)))
                .andExpect(jsonPath("$.pontos[9].negados").value(2))
                .andExpect(jsonPath("$.motivos", hasSize(3)))
                .andExpect(jsonPath("$.motivos[2].chave").value("Sem crédito"))
                .andExpect(jsonPath("$.porEquipamento[0].chave").value("Catraca 2"))
                .andExpect(jsonPath("$.porEquipamento[0].negados").value(3))
                .andExpect(jsonPath("$.porPessoa", hasSize(2)))
                .andExpect(jsonPath("$.porPessoa[0].nome").value("Ana Pedestre"))
                .andExpect(jsonPath("$.porPessoa[0].total").value(3))
                .andExpect(jsonPath("$.porPessoa[0].motivoPrincipal").value("Fora do horário"))
                .andExpect(jsonPath("$.porPessoa[0].cartao").value(nullValue()))
                .andExpect(jsonPath("$.porPessoa[1].idPedestre").value(nullValue()))
                .andExpect(jsonPath("$.porPessoa[1].cartao").value("999"))
                .andExpect(jsonPath("$.porPessoa[1].total").value(2))
                .andExpect(jsonPath("$.porPessoa[1].motivoPrincipal").value("Cartão não cadastrado"));

        // Cartão desconhecido (sem pessoa e negado) não é liberação manual
        mockMvc.perform(get("/api/v1/relatorios/acessos").param("de", "2026-03-11").param("ate", "2026-03-11")
                        .param("origem", "LIBERACAO_MANUAL").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/v1/relatorios/acessos").param("de", "2026-03-11").param("ate", "2026-03-11")
                        .param("origem", "NAO_IDENTIFICADO").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].origem").value("NAO_IDENTIFICADO"))
                .andExpect(jsonPath("$.content[0].cartao").value("999"));
        mockMvc.perform(get("/api/v1/painel").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(jsonPath("$.liberacoesManuais.valor").value(1));

        mockMvc.perform(get("/api/v1/relatorios/negacoes").param("de", "2026-03-11").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenSemRelatorio))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Liberações: manuais do operador e pedidos de exceção com quem decidiu e em quanto tempo")
    void liberacoes() throws Exception {
        PedestreEntity ana = em.createQuery("select p from PedestreEntity p where p.nome = 'Ana Pedestre'",
                PedestreEntity.class).getSingleResult();
        PedestreEntity vitor = em.createQuery("select p from PedestreEntity p where p.nome = 'Vitor Visitante'",
                PedestreEntity.class).getSingleResult();
        acesso(null, "12:30", "ENTRADA", "ATIVO", "Catraca 1", "Mudança");
        em.persist(novo(null, LocalDateTime.of(2026, 3, 10, 9, 0), "ENTRADA", "ATIVO", "Catraca 1", "Entregador"));
        EstacaoSaudeEntity norte = batimento(cliente, 1L, "Portaria Norte", AGORA, 0L);
        em.persist(norte);
        em.persist(pedido(ana, null, "09:00", "09:12", "APROVADA", vitor));
        em.persist(pedido(ana, null, "10:00", "10:30", "RECUSADA", vitor));
        em.persist(pedido(null, "777", "14:00", null, "PENDENTE", null));
        em.flush();

        mockMvc.perform(get("/api/v1/relatorios/liberacoes").param("de", "2026-03-11").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agrupamento").value("HORA"))
                .andExpect(jsonPath("$.manuais").value(2))
                .andExpect(jsonPath("$.manuaisPeriodoAnterior").value(1))
                .andExpect(jsonPath("$.liberados").value(7))
                .andExpect(jsonPath("$.pontos[11].liberados").value(1))
                .andExpect(jsonPath("$.pontos[12].liberados").value(1))
                .andExpect(jsonPath("$.motivos", hasSize(2)))
                .andExpect(jsonPath("$.porEquipamento", hasSize(2)))
                .andExpect(jsonPath("$.pedidosTotal").value(3))
                .andExpect(jsonPath("$.aprovados").value(1))
                .andExpect(jsonPath("$.recusados").value(1))
                .andExpect(jsonPath("$.pendentes").value(1))
                .andExpect(jsonPath("$.minutosMedioDecisao").value(21))
                .andExpect(jsonPath("$.pedidos[0].status").value("PENDENTE"))
                .andExpect(jsonPath("$.pedidos[0].cartao").value("777"))
                .andExpect(jsonPath("$.pedidos[0].nome").value(nullValue()))
                .andExpect(jsonPath("$.pedidos[2].nome").value("Ana Pedestre"))
                .andExpect(jsonPath("$.pedidos[2].estacao").value("Portaria Norte"))
                .andExpect(jsonPath("$.pedidos[2].aprovador").value("Vitor Visitante"))
                .andExpect(jsonPath("$.pedidos[2].minutosDecisao").value(12));

        mockMvc.perform(get("/api/v1/relatorios/liberacoes/lista").param("de", "2026-03-11").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].origem").value("LIBERACAO_MANUAL"));

        mockMvc.perform(get("/api/v1/relatorios/liberacoes").param("de", "2026-03-11").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenSemRelatorio))
                .andExpect(status().isBadRequest());
    }

    private SolicitacaoLiberacaoEntity pedido(PedestreEntity p, String cartao, String hora, String decisao,
                                              String status, PedestreEntity aprovador) {
        SolicitacaoLiberacaoEntity s = new SolicitacaoLiberacaoEntity();
        s.setCliente(cliente);
        s.setPedestre(p);
        s.setCartao(cartao);
        s.setEquipamento("Catraca 1");
        s.setIdEstacao(1L);
        s.setMotivo("Esqueceu o crachá");
        s.setStatus(status);
        s.setDataPedido(AGORA.toLocalDate().atTime(java.time.LocalTime.parse(hora)));
        if (decisao != null) {
            s.setDataDecisao(AGORA.toLocalDate().atTime(java.time.LocalTime.parse(decisao)));
            s.setMotivoDecisao("Conferido pelo síndico");
            s.setAprovador(aprovador);
        }
        return s;
    }

    @Test
    @DisplayName("Ficha da pessoa: presença, frequência de 30 dias, negações e avisos da regra")
    void fichaDaPessoa() throws Exception {
        Long ana = em.createQuery("select p.id from PedestreEntity p where p.nome = 'Ana Pedestre'", Long.class)
                .getSingleResult();
        mockMvc.perform(get("/api/v1/pedestres/" + ana + "/ficha").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Ana Pedestre"))
                .andExpect(jsonPath("$.empresa").value("Alfa"))
                .andExpect(jsonPath("$.regra").value(nullValue()))
                .andExpect(jsonPath("$.avisos[0]").value("Sem regra de acesso"))
                .andExpect(jsonPath("$.acessos.dias").value(30))
                .andExpect(jsonPath("$.acessos.dentroDesde").value("2026-03-11T13:00:00"))
                .andExpect(jsonPath("$.acessos.ultimaPassagem").value("2026-03-11T13:00:00"))
                .andExpect(jsonPath("$.acessos.diasComAcesso").value(2))
                .andExpect(jsonPath("$.acessos.liberados").value(5))
                .andExpect(jsonPath("$.acessos.negados").value(1))
                .andExpect(jsonPath("$.acessos.porDia", hasSize(30)))
                .andExpect(jsonPath("$.acessos.porDia[29].chave").value("2026-03-11"))
                .andExpect(jsonPath("$.acessos.porDia[22].liberados").value(2))
                .andExpect(jsonPath("$.acessos.motivosNegacao[0].chave").value("Fora do horário"))
                .andExpect(jsonPath("$.acessos.ultimos[0].tipo").value("INDEFINIDO"));

        mockMvc.perform(get("/api/v1/pedestres/" + ana + "/ficha").header("Authorization", "Bearer " + tokenSemRelatorio))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Refeições: faixas da empresa, só entradas liberadas, fora do horário à parte, empresa obrigatória")
    void refeicoes() throws Exception {
        EmpresaEntity alvo = new EmpresaEntity();
        alvo.setNome("ALVO Construções");
        alvo.setStatus(Status.ATIVO);
        alvo.setCliente(cliente);
        em.persist(alvo);
        PedestreEntity operario = pessoa("Operário", TipoPedestre.PEDESTRE, cliente, alvo);
        acesso(operario, "06:35", "ENTRADA", "ATIVO", "Refeitório", null);
        acesso(operario, "12:10", "ENTRADA", "ATIVO", "Refeitório", null);
        acesso(operario, "12:40", "SAIDA", "ATIVO", "Refeitório", null);
        acesso(operario, "12:50", "ENTRADA", "INATIVO", "Refeitório", "Fora do horário");
        acesso(operario, "09:00", "ENTRADA", "ATIVO", "Refeitório", null);
        em.flush();

        mockMvc.perform(get("/api/v1/relatorios/refeicoes").param("de", "2026-03-11").param("ate", "2026-03-11")
                        .param("empresaId", String.valueOf(alvo.getId()))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tabela").value("ALVO"))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.foraDoHorario").value(1))
                .andExpect(jsonPath("$.porRefeicao[0].refeicao").value("Café da Manhã"))
                .andExpect(jsonPath("$.porRefeicao[0].quantidade").value(1))
                .andExpect(jsonPath("$.porRefeicao[1].quantidade").value(1))
                .andExpect(jsonPath("$.porDia[0].quantidade").value(2));

        mockMvc.perform(get("/api/v1/relatorios/refeicoes").param("de", "2026-03-11").param("ate", "2026-03-11")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Permanência do mês: pares entrada e saída, entrada aberta até agora, cota em horas e saldo")
    void permanencia() throws Exception {
        PedestreEntity ana = em.createQuery("select p from PedestreEntity p where p.nome = 'Ana Pedestre'",
                PedestreEntity.class).getSingleResult();
        HistoricoCotaEntity cota = new HistoricoCotaEntity();
        cota.setPedestre(ana);
        cota.setCliente(cliente);
        cota.setMes(2); // março, mês de 0 a 11 como o legado grava
        cota.setAno(2026);
        cota.setCotaMensal(10L);
        em.persist(cota);
        em.flush();

        // 04/03 08:00-17:00 (540) + 11/03 08:10-12:00 (230) + 13:00 aberta até 15:30 (150)
        mockMvc.perform(get("/api/v1/relatorios/permanencia").param("mes", "2026-03")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pessoas", hasSize(1)))
                .andExpect(jsonPath("$.pessoas[0].nome").value("Ana Pedestre"))
                .andExpect(jsonPath("$.pessoas[0].minutos").value(920))
                .andExpect(jsonPath("$.pessoas[0].semSaida").value(1))
                .andExpect(jsonPath("$.pessoas[0].cotaMinutos").value(600))
                .andExpect(jsonPath("$.pessoas[0].saldoMinutos").value(-320))
                .andExpect(jsonPath("$.ate").value("2026-03-11T15:30:00"));

        mockMvc.perform(get("/api/v1/relatorios/permanencia").param("mes", "2026-04")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/relatorios/permanencia").header("Authorization", "Bearer " + tokenSemRelatorio))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Saúde das estações: crítica, sem sinal e atenção, da mais urgente para a saudável")
    void saudeDasEstacoes() throws Exception {
        long agoraMs = AGORA.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        EstacaoSaudeEntity norte = batimento(cliente, 1L, "Portaria Norte", AGORA.minusSeconds(30), agoraMs);
        norte.setCatracas("Catraca 1:CONNECTED;Catraca 2:DISCONNECTED");
        em.persist(norte);
        em.persist(batimento(cliente, 2L, "Portaria Sul", AGORA.minusMinutes(10), agoraMs - 600_000));
        EstacaoSaudeEntity recepcao = batimento(cliente, 3L, "Recepção", AGORA.minusSeconds(20), agoraMs);
        recepcao.setDesvioRelogioSeg(30L);
        recepcao.setCatracas("");
        em.persist(recepcao);
        em.persist(batimento(cliente("Outro"), 4L, "De outro cliente", AGORA, agoraMs));
        em.flush();

        mockMvc.perform(get("/api/v1/estacoes/saude").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estacoes", hasSize(3)))
                .andExpect(jsonPath("$.criticas").value(1))
                .andExpect(jsonPath("$.semSinal").value(1))
                .andExpect(jsonPath("$.atencao").value(1))
                .andExpect(jsonPath("$.ok").value(0))
                .andExpect(jsonPath("$.catracas").value(3))
                .andExpect(jsonPath("$.catracasDesconectadas").value(1))
                .andExpect(jsonPath("$.semSinalAposSegundos").value(180))
                .andExpect(jsonPath("$.estacoes[0].nome").value("Portaria Norte"))
                .andExpect(jsonPath("$.estacoes[0].situacao").value("CRITICA"))
                .andExpect(jsonPath("$.estacoes[0].motivos[0]").value("Catraca desconectada: Catraca 2"))
                .andExpect(jsonPath("$.estacoes[0].catracas[1].estado").value("DESCONECTADA"))
                .andExpect(jsonPath("$.estacoes[1].nome").value("Portaria Sul"))
                .andExpect(jsonPath("$.estacoes[1].situacao").value("SEM_SINAL"))
                .andExpect(jsonPath("$.estacoes[1].segundosSemBatimento").value(600))
                .andExpect(jsonPath("$.estacoes[2].nome").value("Recepção"))
                .andExpect(jsonPath("$.estacoes[2].situacao").value("ATENCAO"))
                .andExpect(jsonPath("$.estacoes[2].avisos[0]").value("Relógio adiantado 30 s"));

        String tokenPorteiro = token(usuario("porteiro.saude", PerfilAcesso.PORTEIRO));
        mockMvc.perform(get("/api/v1/estacoes/saude").header("Authorization", "Bearer " + tokenPorteiro))
                .andExpect(status().isBadRequest());
    }

    private static EstacaoSaudeEntity batimento(ClienteEntity dono, Long idEstacao, String nome,
                                                LocalDateTime quando, long syncMs) {
        EstacaoSaudeEntity s = new EstacaoSaudeEntity();
        s.setCliente(dono);
        s.setIdEstacao(idEstacao);
        s.setNomeEstacao(nome);
        s.setDataBatimento(quando);
        s.setCoreOnline(true);
        s.setTopdataOnline(true);
        s.setCatracas("Catraca:CONNECTED");
        s.setSyncPedestreEpoch(syncMs);
        s.setSyncLogEpoch(syncMs);
        s.setSyncIntervaloMin(5);
        s.setTempoRealConectado(true);
        s.setDesvioRelogioSeg(0L);
        return s;
    }

    private ClienteEntity cliente(String nome) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(nome);
        c.setNomeUnidadeOrganizacional("painel-" + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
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

    private void acesso(PedestreEntity p, String hora, String sentido, String tipo, String equipamento, String razao) {
        String[] hm = hora.split(":");
        em.persist(novo(p, AGORA.toLocalDate().atTime(Integer.parseInt(hm[0]), Integer.parseInt(hm[1])),
                sentido, tipo, equipamento, razao));
    }

    private AcessoEntity novo(PedestreEntity p, LocalDateTime data, String sentido, String tipo,
                              String equipamento, String razao) {
        AcessoEntity a = new AcessoEntity();
        a.setPedestre(p);
        a.setCliente(cliente);
        a.setData(data);
        a.setSentido(sentido);
        a.setTipo(tipo);
        a.setEquipamento(equipamento);
        a.setRazao(razao);
        return a;
    }

    private UsuarioEntity usuario(String login, PerfilAcesso perfil) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNome(login);
        u.setLogin(login + "." + System.nanoTime());
        u.setSenha("HASH");
        u.setStatus(Status.ATIVO);
        u.setPerfil(perfil);
        u.setCliente(cliente);
        em.persist(u);
        return u;
    }

    private String token(UsuarioEntity u) {
        return jwtService.generate(u.getId(), cliente.getNomeUnidadeOrganizacional(), u.getPerfil().name());
    }
}
