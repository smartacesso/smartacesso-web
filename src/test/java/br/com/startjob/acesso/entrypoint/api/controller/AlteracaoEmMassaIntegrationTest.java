package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.ResultadoVerificacaoAgendamentos;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.usecase.alteracaoemmassa.VerificarAgendamentosLiberacaoUseCase;
import br.com.startjob.acesso.dataprovider.entity.CargoEntity;
import br.com.startjob.acesso.dataprovider.entity.CentroCustoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.DepartamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.dataprovider.entity.WebPerfilPermissaoEntity;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRegraRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import br.com.startjob.acesso.dataprovider.repository.RegraRepository;
import br.com.startjob.acesso.dataprovider.repository.UsuarioRepository;
import br.com.startjob.acesso.dataprovider.repository.WebPerfilPermissaoRepository;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AlteracaoEmMassaIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ClienteRepository clienteRepository;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private EmpresaRepository empresaRepository;
    @Autowired
    private RegraRepository regraRepository;
    @Autowired
    private PedestreRepository pedestreRepository;
    @Autowired
    private PedestreRegraRepository pedestreRegraRepository;
    @Autowired
    private WebPerfilPermissaoRepository webPerfilPermissaoRepository;
    @Autowired
    private VerificarAgendamentosLiberacaoUseCase verificarAgendamentosLiberacaoUseCase;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    private ClienteEntity clienteA;
    private ClienteEntity clienteB;
    private String jwtAdminA;
    private String jwtOperadorA;
    private String jwtPorteiroA;

    private EmpresaEntity empresaA1;
    private EmpresaEntity empresaA2;
    private DepartamentoEntity deptoA2;
    private CentroCustoEntity centroA2;
    private CargoEntity cargoA2;
    private RegraEntity regraAntigaA;
    private RegraEntity regraNovaCreditoA;

    private PedestreEntity pedestreA1;
    private PedestreEntity pedestreA2;
    private PedestreEntity visitanteA;
    private PedestreEntity pedestreB1;

    @BeforeEach
    void setUp() {
        clienteA = criarCliente("Cliente Bulk A", "bulk-a");
        clienteB = criarCliente("Cliente Bulk B", "bulk-b");

        UsuarioEntity adminA = criarUsuario("Admin A", "admin.bulk.a", PerfilAcesso.ADMINISTRADOR, clienteA);
        UsuarioEntity operadorA = criarUsuario("Operador A", "operador.bulk.a", PerfilAcesso.OPERADOR, clienteA);
        UsuarioEntity porteiroA = criarUsuario("Porteiro A", "porteiro.bulk.a", PerfilAcesso.PORTEIRO, clienteA);

        jwtAdminA = jwtService.generate(adminA.getId(), clienteA.getNomeUnidadeOrganizacional(), adminA.getPerfil().name());
        jwtOperadorA = jwtService.generate(operadorA.getId(), clienteA.getNomeUnidadeOrganizacional(), operadorA.getPerfil().name());
        jwtPorteiroA = jwtService.generate(porteiroA.getId(), clienteA.getNomeUnidadeOrganizacional(), porteiroA.getPerfil().name());

        empresaA1 = criarEmpresa("Empresa A1", clienteA);
        empresaA2 = criarEmpresa("Empresa A2", clienteA);

        deptoA2 = new DepartamentoEntity();
        deptoA2.setNome("Engenharia");
        deptoA2.setEmpresa(empresaA2);
        deptoA2.setRemovido(false);
        empresaA2.getDepartamentos().add(deptoA2);

        centroA2 = new CentroCustoEntity();
        centroA2.setNome("CC-ENG");
        centroA2.setEmpresa(empresaA2);
        centroA2.setRemovido(false);
        empresaA2.getCentros().add(centroA2);

        cargoA2 = new CargoEntity();
        cargoA2.setNome("Arquiteto");
        cargoA2.setEmpresa(empresaA2);
        cargoA2.setRemovido(false);
        empresaA2.getCargos().add(cargoA2);

        empresaA2 = empresaRepository.save(empresaA2);
        deptoA2 = empresaA2.getDepartamentos().get(0);
        centroA2 = empresaA2.getCentros().get(0);
        cargoA2 = empresaA2.getCargos().get(0);

        regraAntigaA = criarRegra("Regra Antiga", clienteA, TipoRegra.ACESSO_HORARIO, TipoPedestre.PEDESTRE);
        regraNovaCreditoA = criarRegra("Regra Créditos", clienteA, TipoRegra.ACESSO_CREDITO, TipoPedestre.AMBOS);
        regraNovaCreditoA.setQtdeDeCreditos(10L);
        regraNovaCreditoA.setDiasValidadeCredito(15L);
        regraNovaCreditoA = regraRepository.save(regraNovaCreditoA);

        pedestreA1 = criarPedestre("Ana Silva", TipoPedestre.PEDESTRE, clienteA, empresaA1);
        pedestreA2 = criarPedestre("Bruno Souza", TipoPedestre.PEDESTRE, clienteA, empresaA1);
        visitanteA = criarPedestre("Visitante Carlos", TipoPedestre.VISITANTE, clienteA, null);
        pedestreB1 = criarPedestre("Pedestre Cliente B", TipoPedestre.PEDESTRE, clienteB, null);

        vincularRegra(pedestreA1, regraAntigaA, false);
        vincularRegra(pedestreA1, regraAntigaA, true); // histórico já removido que não deve perder dataRemovido
        vincularRegra(pedestreA2, regraAntigaA, false);

        entityManager.flush();
        entityManager.clear();
    }

    @Test
    @DisplayName("GET /api/v1/alteracoes-em-massa/pedestres lista apenas PEDESTRE ativos do cliente com regra ativa e respeita permissão")
    void deveListarPedestresApenasDoClienteETipoPedestre() throws Exception {
        mockMvc.perform(get("/api/v1/alteracoes-em-massa/pedestres")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].nome").value("Ana Silva"))
                .andExpect(jsonPath("$.content[0].nomeRegraAtiva").value("Regra Antiga"))
                .andExpect(jsonPath("$.content[1].nome").value("Bruno Souza"))
                .andExpect(jsonPath("$.content[1].nomeRegraAtiva").value("Regra Antiga"));

        // Filtro por nome
        mockMvc.perform(get("/api/v1/alteracoes-em-massa/pedestres")
                        .param("nome", "bruno")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].nome").value("Bruno Souza"));

        // Porteiro não possui ALTERACAO_MASSA_VER
        mockMvc.perform(get("/api/v1/alteracoes-em-massa/pedestres")
                        .header("Authorization", "Bearer " + jwtPorteiroA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"));
    }

    @Test
    @DisplayName("POST /api/v1/alteracoes-em-massa/dados atualiza organização, sempreLiberado e substitui regras respeitando isolamento multi-tenant")
    void deveExecutarAlteracaoEmMassaCompletaComIsolamento() throws Exception {
        LocalDateTime dataRemovidoOriginal = pedestreRegraRepository.findAll().stream()
                .filter(pr -> Boolean.TRUE.equals(pr.getRemovido()))
                .findFirst()
                .orElseThrow()
                .getDataRemovido();

        String body = """
                {
                    "idsPedestres": [%d, %d, %d, %d],
                    "idEmpresa": %d,
                    "idDepartamento": %d,
                    "idCentroCusto": %d,
                    "idCargo": %d,
                    "sempreLiberado": true,
                    "regra": {
                        "idRegra": %d,
                        "validade": "2027-06-30",
                        "qtdeDeCreditos": 25,
                        "diasValidadeCredito": 45
                    }
                }
                """.formatted(
                pedestreA1.getId(),
                pedestreA2.getId(),
                visitanteA.getId(),
                pedestreB1.getId(),
                empresaA2.getId(),
                deptoA2.getId(),
                centroA2.getId(),
                cargoA2.getId(),
                regraNovaCreditoA.getId()
        );

        mockMvc.perform(post("/api/v1/alteracoes-em-massa/dados")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAtualizados").value(2))
                .andExpect(jsonPath("$.organizacaoAtualizada").value(true))
                .andExpect(jsonPath("$.sempreLiberadoAtualizado").value(true))
                .andExpect(jsonPath("$.regraAtualizada").value(true));

        verify(desktopSyncGateway, times(1)).notificarSyncImediato(clienteA.getId());

        entityManager.clear();

        PedestreEntity a1Atualizado = pedestreRepository.findByIdComplete(pedestreA1.getId()).orElseThrow();
        assertEquals(empresaA2.getId(), a1Atualizado.getEmpresa().getId());
        assertEquals(deptoA2.getId(), a1Atualizado.getDepartamento().getId());
        assertEquals(centroA2.getId(), a1Atualizado.getCentroCusto().getId());
        assertEquals(cargoA2.getId(), a1Atualizado.getCargo().getId());
        assertEquals(Boolean.TRUE, a1Atualizado.getSempreLiberado());

        // Visitante e pedestre de outro cliente não podem ter sido alterados
        PedestreEntity visAtualizado = pedestreRepository.findById(visitanteA.getId()).orElseThrow();
        assertNull(visAtualizado.getEmpresa());
        assertNotEquals(Boolean.TRUE, visAtualizado.getSempreLiberado());

        PedestreEntity b1Atualizado = pedestreRepository.findById(pedestreB1.getId()).orElseThrow();
        assertNull(b1Atualizado.getEmpresa());
        assertNotEquals(Boolean.TRUE, b1Atualizado.getSempreLiberado());

        // Verifica regras de pedestreA1: apenas 1 ativa (a nova), e a regra já removida preservou dataRemovido
        List<PedestreRegraEntity> todasRegrasA1 = pedestreRegraRepository.findAll().stream()
                .filter(pr -> pr.getPedestre().getId().equals(pedestreA1.getId()))
                .toList();
        List<PedestreRegraEntity> ativasA1 = todasRegrasA1.stream()
                .filter(pr -> !Boolean.TRUE.equals(pr.getRemovido()))
                .toList();
        assertEquals(1, ativasA1.size());
        assertEquals(regraNovaCreditoA.getId(), ativasA1.get(0).getRegra().getId());
        assertEquals(LocalDate.of(2027, 6, 30), ativasA1.get(0).getValidade());
        assertEquals(25L, ativasA1.get(0).getQtdeDeCreditos());
        assertEquals(25L, ativasA1.get(0).getQtdeTotalDeCreditos());
        assertEquals(45L, ativasA1.get(0).getDiasValidadeCredito());

        assertTrue(todasRegrasA1.stream()
                .anyMatch(pr -> Boolean.TRUE.equals(pr.getRemovido()) && dataRemovidoOriginal.equals(pr.getDataRemovido())));
    }

    @Test
    @DisplayName("POST /api/v1/alteracoes-em-massa/dados suporta selecionarTodosFiltrados com exclusões e bloqueia sempreLiberado sem PEDESTRE_EXCLUIR")
    void deveSuportarSelecaoPorFiltroEValidarPermissaoSempreLiberado() throws Exception {
        // Concede ALTERACAO_MASSA_EDITAR ao OPERADOR sem conceder PEDESTRE_EXCLUIR
        WebPerfilPermissaoEntity perm = new WebPerfilPermissaoEntity();
        perm.setCliente(clienteA);
        perm.setPerfil(PerfilAcesso.OPERADOR);
        perm.setCodigoPermissao(WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo());
        perm.setHabilitado(true);
        webPerfilPermissaoRepository.save(perm);
        entityManager.flush();

        // Operador tenta alterar sempreLiberado -> bloqueado
        String tentativaSempreLiberado = """
                {
                    "idsPedestres": [%d],
                    "sempreLiberado": true
                }
                """.formatted(pedestreA1.getId());

        mockMvc.perform(post("/api/v1/alteracoes-em-massa/dados")
                        .header("Authorization", "Bearer " + jwtOperadorA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tentativaSempreLiberado))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Você não possui permissão para alterar 'Sempre liberado' em massa."));

        // Admin usa selecionarTodosFiltrados excluindo pedestreA2
        String porFiltro = """
                {
                    "selecionarTodosFiltrados": true,
                    "filtro": {
                        "idEmpresa": %d
                    },
                    "idsExcluidos": [%d],
                    "idEmpresa": %d
                }
                """.formatted(empresaA1.getId(), pedestreA2.getId(), empresaA2.getId());

        mockMvc.perform(post("/api/v1/alteracoes-em-massa/dados")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(porFiltro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAtualizados").value(1));

        entityManager.clear();
        assertEquals(empresaA2.getId(), pedestreRepository.findById(pedestreA1.getId()).orElseThrow().getEmpresa().getId());
        assertEquals(empresaA1.getId(), pedestreRepository.findById(pedestreA2.getId()).orElseThrow().getEmpresa().getId());
    }

    @Test
    @DisplayName("POST /api/v1/alteracoes-em-massa/justificativas + VerificarAgendamentosLiberacaoUseCase executa ciclo completo de ativação e expiração")
    void deveExecutarCicloCompletoJustificativaEAgendamento() throws Exception {
        LocalDateTime agora = LocalDateTime.now().withNano(0);
        LocalDateTime inicioVigente = agora.minusHours(1);
        LocalDateTime fimVigente = agora.plusHours(2);

        // 1) Período vigente libera imediatamente pedestreA1
        String bodyVigente = """
                {
                    "idsPedestres": [%d],
                    "dataInicio": "%s",
                    "dataFim": "%s",
                    "justificativa": "Liberação emergencial com texto bem acima de 30 caracteres"
                }
                """.formatted(pedestreA1.getId(), inicioVigente, fimVigente);

        mockMvc.perform(post("/api/v1/alteracoes-em-massa/justificativas")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyVigente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAtualizados").value(1))
                .andExpect(jsonPath("$.liberadoImediatamente").value(true));

        // 2) Período futuro agenda sem liberar pedestreA2
        LocalDateTime inicioFuturo = agora.plusHours(3);
        LocalDateTime fimFuturo = agora.plusHours(5);

        String bodyFuturo = """
                {
                    "idsPedestres": [%d],
                    "dataInicio": "%s",
                    "dataFim": "%s",
                    "justificativa": "Visita técnica"
                }
                """.formatted(pedestreA2.getId(), inicioFuturo, fimFuturo);

        mockMvc.perform(post("/api/v1/alteracoes-em-massa/justificativas")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyFuturo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAtualizados").value(1))
                .andExpect(jsonPath("$.liberadoImediatamente").value(false));

        entityManager.clear();

        PedestreEntity a1 = pedestreRepository.findById(pedestreA1.getId()).orElseThrow();
        assertEquals(Boolean.TRUE, a1.getSempreLiberado());
        assertEquals(Boolean.TRUE, a1.getAgendamentoLiberado());
        assertEquals(30, a1.getJustificativa().length());
        assertTrue(a1.getObservacoes().startsWith("Agendamento liberado | inicio : "));

        PedestreEntity a2 = pedestreRepository.findById(pedestreA2.getId()).orElseThrow();
        assertNotEquals(Boolean.TRUE, a2.getSempreLiberado());
        assertEquals(Boolean.FALSE, a2.getAgendamentoLiberado());
        assertEquals("Visita técnica", a2.getJustificativa());

        reset(desktopSyncGateway);

        // 3) Simula passagem do tempo para +4h: pedestreA1 expira e pedestreA2 ativa!
        LocalDateTime quatroHorasDepois = agora.plusHours(4);
        ResultadoVerificacaoAgendamentos ciclo1 = verificarAgendamentosLiberacaoUseCase.execute(quatroHorasDepois);

        assertEquals(1, ciclo1.ativados());
        assertEquals(1, ciclo1.expirados());
        verify(desktopSyncGateway, times(1)).notificarSyncImediato(clienteA.getId());

        entityManager.clear();

        PedestreEntity a1Expirado = pedestreRepository.findById(pedestreA1.getId()).orElseThrow();
        assertEquals(Boolean.FALSE, a1Expirado.getSempreLiberado());
        assertNull(a1Expirado.getDataInicioPeriodoAgendamento());
        assertNull(a1Expirado.getDataFimPeriodoAgendamento());
        assertNull(a1Expirado.getAgendamentoLiberado());
        assertEquals("", a1Expirado.getJustificativa());
        assertTrue(a1Expirado.getObservacoes().startsWith("Atualizado : "));

        PedestreEntity a2Ativado = pedestreRepository.findById(pedestreA2.getId()).orElseThrow();
        assertEquals(Boolean.TRUE, a2Ativado.getSempreLiberado());
        assertEquals(Boolean.TRUE, a2Ativado.getAgendamentoLiberado());
        assertTrue(a2Ativado.getObservacoes().contains("JUSTIFICATIVA: Visita técnica"));

        // 4) Simula passagem do tempo para +6h: pedestreA2 expira!
        ResultadoVerificacaoAgendamentos ciclo2 = verificarAgendamentosLiberacaoUseCase.execute(agora.plusHours(6));
        assertEquals(0, ciclo2.ativados());
        assertEquals(1, ciclo2.expirados());
    }

    private ClienteEntity criarCliente(String nome, String unidade) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(nome);
        c.setNomeUnidadeOrganizacional(unidade);
        c.setStatus(Status.ATIVO);
        c.setRemovido(false);
        return clienteRepository.save(c);
    }

    private UsuarioEntity criarUsuario(String nome, String login, PerfilAcesso perfil, ClienteEntity cliente) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNome(nome);
        u.setLogin(login);
        u.setSenha("hash");
        u.setPerfil(perfil);
        u.setStatus(Status.ATIVO);
        u.setAcessaWeb(true);
        u.setCliente(cliente);
        u.setRemovido(false);
        return usuarioRepository.save(u);
    }

    private EmpresaEntity criarEmpresa(String nome, ClienteEntity cliente) {
        EmpresaEntity e = new EmpresaEntity();
        e.setNome(nome);
        e.setStatus(Status.ATIVO);
        e.setCliente(cliente);
        e.setRemovido(false);
        return empresaRepository.save(e);
    }

    private RegraEntity criarRegra(String nome, ClienteEntity cliente, TipoRegra tipo, TipoPedestre tipoPedestre) {
        RegraEntity r = new RegraEntity();
        r.setNome(nome);
        r.setStatus(Status.ATIVO);
        r.setTipo(tipo);
        r.setTipoPedestre(tipoPedestre);
        r.setCliente(cliente);
        r.setRemovido(false);
        return regraRepository.save(r);
    }

    private PedestreEntity criarPedestre(String nome, TipoPedestre tipo, ClienteEntity cliente, EmpresaEntity empresa) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setTipo(tipo);
        p.setStatus(Status.ATIVO);
        p.setCliente(cliente);
        p.setEmpresa(empresa);
        p.setSempreLiberado(false);
        p.setRemovido(false);
        return pedestreRepository.save(p);
    }

    private void vincularRegra(PedestreEntity pedestre, RegraEntity regra, boolean removido) {
        PedestreRegraEntity pr = new PedestreRegraEntity();
        pr.setPedestre(pedestre);
        pr.setRegra(regra);
        pr.setRemovido(removido);
        if (removido) {
            pr.setDataRemovido(LocalDateTime.of(2025, 1, 15, 10, 0, 0));
        }
        pedestreRegraRepository.save(pr);
    }
}
