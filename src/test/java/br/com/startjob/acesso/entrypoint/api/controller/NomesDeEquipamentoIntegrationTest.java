package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.ConfiguracaoDesktopEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoSaudeEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * O acesso grava o código do equipamento; relatórios, painel e tela de equipamentos mostram o nome dado na
 * estação (backup de equipamentos do Core). A lista do filtro separa os atuais dos antigos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class NomesDeEquipamentoIntegrationTest {

    private static final String BACKUP = """
            [{"identifier":"TopData Catraca 1 3570","name":"LINEA ENTRADA","innerNumber":1},
             {"identifier":"TopData Catraca 55 3570","name":"PORTA DE VIDRO","innerNumber":55},
             {"identifier":"TopData Acesso 20 3570","name":"","innerNumber":20}]""";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;

    private ClienteEntity cliente;
    private String token;
    private final LocalDate hoje = LocalDate.now();

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Condomínio Nomes");
        cliente.setNomeUnidadeOrganizacional("nomes-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);

        ConfiguracaoDesktopEntity cfg = new ConfiguracaoDesktopEntity();
        cfg.setCliente(cliente);
        cfg.setBackupDevices(BACKUP);
        em.persist(cfg);
        EstacaoEntity estacao = new EstacaoEntity();
        estacao.setCliente(cliente);
        estacao.setNome("servidor");
        estacao.setLogin("servidor-" + System.nanoTime());
        estacao.setSenha("x");
        estacao.setStatus(Status.ATIVO);
        estacao.setConfiguracao(cfg);
        em.persist(estacao);

        PedestreEntity ana = new PedestreEntity();
        ana.setNome("Ana");
        ana.setTipo(TipoPedestre.PEDESTRE);
        ana.setStatus(Status.ATIVO);
        ana.setCliente(cliente);
        em.persist(ana);

        LocalDateTime agora = LocalDateTime.now();
        acesso(ana, agora.minusMinutes(20), "TopData Catraca 1 3570");
        acesso(ana, agora.minusMinutes(10), "TopData Catraca 1 3570");
        acesso(ana, agora.minusDays(1), "PORTA LOJA");
        acesso(ana, agora.minusDays(50), "ENTRADA 1");

        UsuarioEntity admin = new UsuarioEntity();
        admin.setNome("admin");
        admin.setLogin("admin.nomes." + System.nanoTime());
        admin.setSenha("HASH");
        admin.setStatus(Status.ATIVO);
        admin.setPerfil(PerfilAcesso.ADMINISTRADOR);
        admin.setCliente(cliente);
        em.persist(admin);
        em.flush();
        token = jwtService.generate(admin.getId(), cliente.getNomeUnidadeOrganizacional(), admin.getPerfil().name());
    }

    @Test
    @DisplayName("Lista do filtro: atuais primeiro com o nome da estação; sem passagem há 30 dias fica como antigo")
    void listaDoFiltro() throws Exception {
        mockMvc.perform(get("/api/v1/relatorios/acessos/equipamentos").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].nome").value("LINEA ENTRADA"))
                .andExpect(jsonPath("$[0].codigo").value("TopData Catraca 1 3570"))
                .andExpect(jsonPath("$[0].atual").value(true))
                .andExpect(jsonPath("$[1].nome").value("PORTA DE VIDRO"))
                .andExpect(jsonPath("$[1].atual").value(true))
                .andExpect(jsonPath("$[2].nome").value("PORTA LOJA"))
                .andExpect(jsonPath("$[3].nome").value("TopData Acesso 20 3570"))
                .andExpect(jsonPath("$[4].nome").value("ENTRADA 1"))
                .andExpect(jsonPath("$[4].atual").value(false));
    }

    @Test
    @DisplayName("Tabela, gráfico por equipamento e CSV mostram o nome; o filtro continua pelo código")
    void relatorioComNome() throws Exception {
        String de = hoje.minusDays(60).toString();
        String ate = hoje.toString();
        mockMvc.perform(get("/api/v1/relatorios/acessos").param("de", ate).param("ate", ate)
                        .param("equipamento", "TopData Catraca 1 3570")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].equipamento").value("LINEA ENTRADA"));

        mockMvc.perform(get("/api/v1/relatorios/acessos/serie").param("de", de).param("ate", ate)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.porEquipamento[0].chave").value("LINEA ENTRADA"))
                .andExpect(jsonPath("$.porEquipamento[0].total").value(2));

        String csv = new String(mockMvc.perform(get("/api/v1/relatorios/acessos/exportar")
                        .param("de", de).param("ate", ate).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(csv).contains(";LINEA ENTRADA;").doesNotContain("TopData Catraca 1 3570")
                .contains(";ENTRADA 1;");
    }

    @Test
    @DisplayName("Equipamentos: a catraca que a estação informa pelo nome recebe os giros gravados com o código")
    void situacaoPeloNome() throws Exception {
        EstacaoSaudeEntity s = new EstacaoSaudeEntity();
        s.setCliente(cliente);
        s.setIdEstacao(9L);
        s.setNomeEstacao("servidor");
        s.setDataBatimento(LocalDateTime.now().minusSeconds(30));
        s.setCoreOnline(true);
        s.setTopdataOnline(true);
        s.setCatracas("LINEA ENTRADA:CONNECTED");
        em.persist(s);
        em.flush();

        mockMvc.perform(get("/api/v1/equipamentos/situacao").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.catracas", hasSize(2)))
                .andExpect(jsonPath("$.catracas[?(@.nome == 'LINEA ENTRADA')].giros24h").value(2))
                .andExpect(jsonPath("$.catracas[?(@.nome == 'TopData Catraca 1 3570')]", hasSize(0)));
    }

    private void acesso(PedestreEntity p, LocalDateTime data, String equipamento) {
        AcessoEntity a = new AcessoEntity();
        a.setPedestre(p);
        a.setCliente(cliente);
        a.setData(data);
        a.setSentido("ENTRADA");
        a.setTipo("ATIVO");
        a.setEquipamento(equipamento);
        em.persist(a);
    }
}
