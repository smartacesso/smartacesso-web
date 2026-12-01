package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.usecase.totem.ListarAprovacoesTotemPendentesUseCase;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.ParametroEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.dataprovider.entity.WebPerfilPermissaoEntity;
import br.com.startjob.acesso.dataprovider.repository.CadastroExternoRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import br.com.startjob.acesso.dataprovider.repository.ParametroRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AprovacaoTotemIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private PedestreRepository pedestreRepository;

    @Autowired
    private CadastroExternoRepository cadastroExternoRepository;

    @Autowired
    private WebPerfilPermissaoRepository webPerfilPermissaoRepository;

    @Autowired
    private ParametroRepository parametroRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JwtService jwtService;

    private ClienteEntity clienteA;
    private ClienteEntity clienteB;
    private EmpresaEntity empresaA;
    private EmpresaEntity empresaB;
    private String jwtAdminA;
    private String jwtOperadorA;
    private String jwtCuidadorA;

    @BeforeEach
    void setUp() {
        clienteA = new ClienteEntity();
        clienteA.setNome("Condomínio A");
        clienteA.setNomeUnidadeOrganizacional("aprovacao-totem-a");
        clienteA.setStatus(Status.ATIVO);
        clienteA = clienteRepository.save(clienteA);

        clienteB = new ClienteEntity();
        clienteB.setNome("Condomínio B");
        clienteB.setNomeUnidadeOrganizacional("aprovacao-totem-b");
        clienteB.setStatus(Status.ATIVO);
        clienteB = clienteRepository.save(clienteB);

        UsuarioEntity adminA = criarUsuario("Admin A", "admin.totem.a", PerfilAcesso.ADMINISTRADOR, clienteA);
        UsuarioEntity operadorA = criarUsuario("Operador A", "operador.totem.a", PerfilAcesso.OPERADOR, clienteA);
        UsuarioEntity cuidadorA = criarUsuario("Cuidador A", "cuidador.totem.a", PerfilAcesso.CUIDADOR, clienteA);

        jwtAdminA = jwtService.generate(adminA.getId(), clienteA.getNomeUnidadeOrganizacional(), adminA.getPerfil().name());
        jwtOperadorA = jwtService.generate(operadorA.getId(), clienteA.getNomeUnidadeOrganizacional(), operadorA.getPerfil().name());
        jwtCuidadorA = jwtService.generate(cuidadorA.getId(), clienteA.getNomeUnidadeOrganizacional(), cuidadorA.getPerfil().name());

        empresaA = new EmpresaEntity();
        empresaA.setNome("Empresa Alfa A");
        empresaA.setStatus(Status.ATIVO);
        empresaA.setCliente(clienteA);
        empresaA = empresaRepository.save(empresaA);

        empresaB = new EmpresaEntity();
        empresaB.setNome("Empresa Beta B");
        empresaB.setStatus(Status.ATIVO);
        empresaB.setCliente(clienteB);
        empresaB = empresaRepository.save(empresaB);
    }

    @Test
    @DisplayName("GET /api/v1/aprovacoes-totem deve ordenar por dataCriacao DESC, isolar multi-tenant e filtrar apenas pendentes ativos do totem")
    void deveListarApenasPendentesDoClienteOrdenadosPorDataCriacaoDesc() throws Exception {
        PedestreEntity pedestreComFalhaFacial = new PedestreEntity();
        pedestreComFalhaFacial.setNome("Visitante Falha Facial");
        pedestreComFalhaFacial.setCpf("22233344455");
        pedestreComFalhaFacial.setTipo(TipoPedestre.VISITANTE);
        pedestreComFalhaFacial.setStatus(Status.ATIVO);
        pedestreComFalhaFacial.setCliente(clienteA);
        pedestreComFalhaFacial = pedestreRepository.save(pedestreComFalhaFacial);

        byte[] fotoMaisRecente = new byte[]{7, 8, 9};
        String fotoMaisRecenteBase64 = Base64.getEncoder().encodeToString(fotoMaisRecente);

        CadastroExternoEntity pendenteAntigo = salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "11122233344", "Visitante Antigo", "Primeira chegada", null, false
        );

        CadastroExternoEntity pendenteRecente = salvarCadastro(
                clienteA, empresaA, pedestreComFalhaFacial,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "22233344455", "Visitante Recente", "[Facial pendente] Reenviar", fotoMaisRecente, false
        );

        // Registros que NÃO devem aparecer na listagem:
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.APROVADO,
                "33344455566", "Ja Aprovado", null, null, false
        );
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.RECUSADO,
                "44455566677", "Ja Recusado", null, null, false
        );
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "55566677788", "Removido", null, null, true
        );
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.CADASTRO_INTERNO_COMPLETO,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "66677788899", "Outro Tipo", null, null, false
        );
        salvarCadastro(
                clienteB, empresaB, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "77788899900", "Outro Tenant", null, null, false
        );

        entityManager.flush();

        // Ajusta DATA_CRIACAO explicitamente para validar ordenação determinística DESC
        entityManager.createQuery("update CadastroExternoEntity c set c.dataCriacao = :dt where c.id = :id")
                .setParameter("dt", LocalDateTime.of(2026, 12, 1, 9, 0))
                .setParameter("id", pendenteAntigo.getId())
                .executeUpdate();
        entityManager.createQuery("update CadastroExternoEntity c set c.dataCriacao = :dt where c.id = :id")
                .setParameter("dt", LocalDateTime.of(2026, 12, 1, 11, 30))
                .setParameter("id", pendenteRecente.getId())
                .executeUpdate();
        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/api/v1/aprovacoes-totem")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(pendenteRecente.getId()))
                .andExpect(jsonPath("$.content[0].nomeVisitante").value("Visitante Recente"))
                .andExpect(jsonPath("$.content[0].cpfVisitante").value("22233344455"))
                .andExpect(jsonPath("$.content[0].idEmpresa").value(empresaA.getId()))
                .andExpect(jsonPath("$.content[0].nomeEmpresa").value("Empresa Alfa A"))
                .andExpect(jsonPath("$.content[0].observacaoTotem").value("[Facial pendente] Reenviar"))
                .andExpect(jsonPath("$.content[0].fotoBase64").value(fotoMaisRecenteBase64))
                .andExpect(jsonPath("$.content[0].possuiFoto").value(true))
                .andExpect(jsonPath("$.content[0].idPedestre").value(pedestreComFalhaFacial.getId()))
                .andExpect(jsonPath("$.content[1].id").value(pendenteAntigo.getId()))
                .andExpect(jsonPath("$.content[1].nomeVisitante").value("Visitante Antigo"))
                .andExpect(jsonPath("$.content[1].cpfVisitante").value("11122233344"))
                .andExpect(jsonPath("$.content[1].fotoBase64").doesNotExist())
                .andExpect(jsonPath("$.content[1].possuiFoto").value(false))
                .andExpect(jsonPath("$.content[1].idPedestre").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/v1/aprovacoes-totem deve mascarar CPF quando perfil tem APROVACAO_TOTEM_VER mas não tem PEDESTRE_DADOS_SENSIVEIS_VER")
    void deveMascararCpfSemPermissaoDadosSensiveis() throws Exception {
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "12345678901", "Visitante Sigiloso", "Visita", null, false
        );

        // Habilita APROVACAO_TOTEM_VER para CUIDADOR (que não tem PEDESTRE_DADOS_SENSIVEIS_VER)
        WebPerfilPermissaoEntity permVerTotem = new WebPerfilPermissaoEntity();
        permVerTotem.setCliente(clienteA);
        permVerTotem.setPerfil(PerfilAcesso.CUIDADOR);
        permVerTotem.setCodigoPermissao(WebPermissao.APROVACAO_TOTEM_VER.getCodigo());
        permVerTotem.setHabilitado(Boolean.TRUE);
        webPerfilPermissaoRepository.save(permVerTotem);

        WebPerfilPermissaoEntity permSensivelDesabilitada = new WebPerfilPermissaoEntity();
        permSensivelDesabilitada.setCliente(clienteA);
        permSensivelDesabilitada.setPerfil(PerfilAcesso.CUIDADOR);
        permSensivelDesabilitada.setCodigoPermissao(WebPermissao.PEDESTRE_DADOS_SENSIVEIS_VER.getCodigo());
        permSensivelDesabilitada.setHabilitado(Boolean.FALSE);
        webPerfilPermissaoRepository.save(permSensivelDesabilitada);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/api/v1/aprovacoes-totem")
                        .header("Authorization", "Bearer " + jwtCuidadorA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].nomeVisitante").value("Visitante Sigiloso"))
                .andExpect(jsonPath("$.content[0].cpfVisitante").value(ListarAprovacoesTotemPendentesUseCase.CPF_MASCARADO));
    }

    @Test
    @DisplayName("GET /api/v1/aprovacoes-totem deve bloquear usuário sem permissão APROVACAO_TOTEM_VER")
    void deveBloquearUsuarioSemPermissaoAprovacaoTotemVer() throws Exception {
        mockMvc.perform(get("/api/v1/aprovacoes-totem")
                        .header("Authorization", "Bearer " + jwtOperadorA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Você não possui permissão para visualizar aprovações pendentes do totem."));
    }

    @Test
    @DisplayName("GET /api/v1/aprovacoes-totem/pendentes/count deve contar apenas pendentes ativos do totem do cliente logado")
    void deveContarApenasPendentesAtivosDoClienteLogado() throws Exception {
        // 2 pendentes válidos para clienteA
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "11122233344", "Pendente 1", "Visita 1", null, false
        );
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "22233344455", "Pendente 2", "Visita 2", null, false
        );

        // Registros que NÃO devem entrar na contagem:
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.APROVADO,
                "33344455566", "Aprovado", null, null, false
        );
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.RECUSADO,
                "44455566677", "Recusado", null, null, false
        );
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "55566677788", "Removido", null, null, true
        );
        salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.CADASTRO_INTERNO_COMPLETO,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "66677788899", "Outro Tipo", null, null, false
        );
        salvarCadastro(
                clienteB, empresaB, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "77788899900", "Outro Tenant", null, null, false
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/api/v1/aprovacoes-totem/pendentes/count")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadePendentes").value(2));
    }

    @Test
    @DisplayName("GET /api/v1/aprovacoes-totem/pendentes/count deve retornar 0 quando não houver pendentes do cliente")
    void deveRetornarZeroQuandoSemPendentesDoCliente() throws Exception {
        salvarCadastro(
                clienteB, empresaB, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "77788899900", "Outro Tenant", null, null, false
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/api/v1/aprovacoes-totem/pendentes/count")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadePendentes").value(0));
    }

    @Test
    @DisplayName("GET /api/v1/aprovacoes-totem/pendentes/count deve bloquear usuário sem permissão APROVACAO_TOTEM_VER")
    void deveBloquearContagemQuandoUsuarioSemPermissaoAprovacaoTotemVer() throws Exception {
        mockMvc.perform(get("/api/v1/aprovacoes-totem/pendentes/count")
                        .header("Authorization", "Bearer " + jwtOperadorA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Você não possui permissão para visualizar aprovações pendentes do totem."));
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/aprovar deve criar visitante com regra padrão, cartão=CPF e marcar solicitação como APROVADO quando sem facial")
    void deveAprovarSolicitacaoNovoVisitanteSemFacial() throws Exception {
        byte[] foto = new byte[]{10, 20, 30};
        CadastroExternoEntity solicitacao = salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "12345678901", "Visitante Novo Totem", "Visita técnica", foto, false
        );
        solicitacao.setToken(987654321L);
        solicitacao = cadastroExternoRepository.save(solicitacao);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(post("/api/v1/aprovacoes-totem/" + solicitacao.getId() + "/aprovar")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"))
                .andExpect(jsonPath("$.mensagem").value("Visitante aprovado e liberado com sucesso."))
                .andExpect(jsonPath("$.idSolicitacao").value(solicitacao.getId()))
                .andExpect(jsonPath("$.idPedestre").isNumber())
                .andExpect(jsonPath("$.nomeVisitante").value("Visitante Novo Totem"))
                .andExpect(jsonPath("$.cpfVisitante").value("12345678901"))
                .andExpect(jsonPath("$.idEmpresa").value(empresaA.getId()))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Alfa A"));

        entityManager.flush();
        entityManager.clear();

        CadastroExternoEntity atualizada = cadastroExternoRepository.findByIdComplete(solicitacao.getId()).orElseThrow();
        assertEquals(StatusCadastroExterno.APROVADO, atualizada.getStatusCadastroExterno());
        assertNull(atualizada.getToken());
        assertNotNull(atualizada.getDataDecisao());
        assertNotNull(atualizada.getDataCadastroDaFace());
        assertNotNull(atualizada.getPedestre());

        List<PedestreEntity> pedestres = pedestreRepository.findByCpfAndClienteComplete("12345678901", clienteA.getId());
        assertEquals(1, pedestres.size());
        PedestreEntity visitante = pedestres.get(0);
        assertEquals(TipoPedestre.VISITANTE, visitante.getTipo());
        assertEquals(Status.ATIVO, visitante.getStatus());
        assertEquals("12345678901", visitante.getCodigoCartaoAcesso());
        assertEquals("Empresa Alfa A", visitante.getEmpresaVisitada());
        assertEquals(empresaA.getId(), visitante.getEmpresaVisitadaRef().getId());
        assertArrayEquals(foto, visitante.getFoto());
        assertFalse(visitante.getRegras().isEmpty());
        assertEquals(1L, visitante.getRegras().get(0).getQtdeDeCreditos());
        assertEquals(1L, visitante.getRegras().get(0).getQtdeTotalDeCreditos());
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/aprovar deve gravar visitante e manter pendente com [Facial pendente] quando ENVIO_FACIAL=true e desktop offline")
    void deveManterPendenteQuandoEnvioFacialAtivoEDesktopOffline() throws Exception {
        ParametroEntity paramFacial = new ParametroEntity();
        paramFacial.setCliente(clienteA);
        paramFacial.setNome(ParametroCatalogo.ENVIO_FACIAL.getNomePersistido());
        paramFacial.setValor("true");
        paramFacial.setRemovido(false);
        parametroRepository.save(paramFacial);

        CadastroExternoEntity solicitacao = salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "99988877766", "Visitante Facial Pendente", "Acesso sala 2", new byte[]{1, 2, 3}, false
        );
        solicitacao.setToken(555444333L);
        solicitacao = cadastroExternoRepository.save(solicitacao);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(post("/api/v1/aprovacoes-totem/" + solicitacao.getId() + "/aprovar")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDENTE_FACIAL"))
                .andExpect(jsonPath("$.mensagem").value("Visitante gravado, mas o envio facial falhou. A solicitação permanece pendente."))
                .andExpect(jsonPath("$.idSolicitacao").value(solicitacao.getId()))
                .andExpect(jsonPath("$.idPedestre").isNumber())
                .andExpect(jsonPath("$.cpfVisitante").value("99988877766"));

        entityManager.flush();
        entityManager.clear();

        CadastroExternoEntity atualizada = cadastroExternoRepository.findByIdComplete(solicitacao.getId()).orElseThrow();
        assertEquals(StatusCadastroExterno.AGUARDANDO_APROVACAO, atualizada.getStatusCadastroExterno());
        assertNotNull(atualizada.getPedestre());
        assertEquals(555444333L, atualizada.getToken());
        assertTrue(atualizada.getObservacaoTotem().contains("[Facial pendente] Falha ao enviar aos equipamentos faciais — tente aprovar novamente."));
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/aprovar deve isolar multi-tenant e rejeitar solicitação de outro cliente")
    void deveRejeitarAprovacaoDeOutroTenant() throws Exception {
        CadastroExternoEntity solOutroCliente = salvarCadastro(
                clienteB, empresaB, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "77788899900", "Outro Tenant", null, null, false
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(post("/api/v1/aprovacoes-totem/" + solOutroCliente.getId() + "/aprovar")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Solicitação não encontrada ou já decidida."));
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/aprovar deve bloquear usuário sem permissão APROVACAO_TOTEM_EDITAR")
    void deveBloquearAprovacaoQuandoUsuarioSemPermissaoEditar() throws Exception {
        CadastroExternoEntity solicitacao = salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "11122233344", "Visitante Sem Permissão", null, null, false
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(post("/api/v1/aprovacoes-totem/" + solicitacao.getId() + "/aprovar")
                        .header("Authorization", "Bearer " + jwtOperadorA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Você não possui permissão para aprovar solicitações do totem."));
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/recusar deve gravar RECUSADO, motivoRecusa, dataDecisao, token=null, não criar Pedestre, reduzir pendentes e rejeitar recusa duplicada")
    void deveRecusarSolicitacaoPendenteE2E() throws Exception {
        CadastroExternoEntity solicitacao = salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "44455566677", "Visitante Recusado Totem", "Visita não prevista", new byte[]{1, 2, 3}, false
        );
        solicitacao.setToken(123123123L);
        solicitacao = cadastroExternoRepository.save(solicitacao);

        entityManager.flush();
        entityManager.clear();

        // Confirma 1 pendente antes da recusa
        mockMvc.perform(get("/api/v1/aprovacoes-totem/pendentes/count")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadePendentes").value(1));

        // Executa recusa
        mockMvc.perform(post("/api/v1/aprovacoes-totem/" + solicitacao.getId() + "/recusar")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "motivoRecusa": "  Visitante não autorizado pela empresa.  "
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECUSADO"))
                .andExpect(jsonPath("$.mensagem").value("Solicitação recusada."))
                .andExpect(jsonPath("$.idSolicitacao").value(solicitacao.getId()))
                .andExpect(jsonPath("$.idPedestre").doesNotExist())
                .andExpect(jsonPath("$.nomeVisitante").value("Visitante Recusado Totem"))
                .andExpect(jsonPath("$.cpfVisitante").value("44455566677"))
                .andExpect(jsonPath("$.idEmpresa").value(empresaA.getId()))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Alfa A"));

        entityManager.flush();
        entityManager.clear();

        // Valida persistência no banco
        CadastroExternoEntity atualizada = cadastroExternoRepository.findByIdComplete(solicitacao.getId()).orElseThrow();
        assertEquals(StatusCadastroExterno.RECUSADO, atualizada.getStatusCadastroExterno());
        assertEquals("Visitante não autorizado pela empresa.", atualizada.getMotivoRecusa());
        assertNotNull(atualizada.getDataDecisao());
        assertNull(atualizada.getToken());
        assertNull(atualizada.getPedestre());

        // Garante que nenhum Pedestre foi criado
        List<PedestreEntity> pedestres = pedestreRepository.findByCpfAndClienteComplete("44455566677", clienteA.getId());
        assertTrue(pedestres.isEmpty());

        // Confirma redução do contador de pendentes para 0
        mockMvc.perform(get("/api/v1/aprovacoes-totem/pendentes/count")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadePendentes").value(0));

        // Tentativa de recusar novamente retorna 400
        mockMvc.perform(post("/api/v1/aprovacoes-totem/" + solicitacao.getId() + "/recusar")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "motivoRecusa": "Tentativa duplicada"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Solicitação não encontrada ou já decidida."));
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/recusar deve bloquear usuário sem permissão APROVACAO_TOTEM_EDITAR e isolar multi-tenant")
    void deveBloquearRecusaSemPermissaoEOutroTenant() throws Exception {
        CadastroExternoEntity solClienteA = salvarCadastro(
                clienteA, empresaA, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "55544433322", "Visitante Cliente A", null, null, false
        );
        CadastroExternoEntity solClienteB = salvarCadastro(
                clienteB, empresaB, null,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                "66655544433", "Visitante Cliente B", null, null, false
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(post("/api/v1/aprovacoes-totem/" + solClienteA.getId() + "/recusar")
                        .header("Authorization", "Bearer " + jwtOperadorA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "motivoRecusa": "Sem permissão"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Você não possui permissão para recusar solicitações do totem."));

        mockMvc.perform(post("/api/v1/aprovacoes-totem/" + solClienteB.getId() + "/recusar")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "motivoRecusa": "Outro tenant"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Solicitação não encontrada ou já decidida."));
    }

    private UsuarioEntity criarUsuario(String nome, String login, PerfilAcesso perfil, ClienteEntity cliente) {
        UsuarioEntity usuario = new UsuarioEntity();
        usuario.setNome(nome);
        usuario.setLogin(login);
        usuario.setSenha("hash-teste");
        usuario.setStatus(Status.ATIVO);
        usuario.setPerfil(perfil);
        usuario.setCliente(cliente);
        return usuarioRepository.save(usuario);
    }

    private CadastroExternoEntity salvarCadastro(
            ClienteEntity cliente,
            EmpresaEntity empresa,
            PedestreEntity pedestre,
            TipoCadastroExterno tipo,
            StatusCadastroExterno status,
            String cpf,
            String nome,
            String observacao,
            byte[] foto,
            boolean removido
    ) {
        CadastroExternoEntity entity = new CadastroExternoEntity();
        entity.setCliente(cliente);
        entity.setEmpresa(empresa);
        entity.setPedestre(pedestre);
        entity.setTipo(tipo);
        entity.setStatusCadastroExterno(status);
        entity.setCpfVisitante(cpf);
        entity.setNomeVisitante(nome);
        entity.setObservacaoTotem(observacao);
        entity.setPrimeiraFoto(foto);
        entity.setRemovido(removido);
        return cadastroExternoRepository.save(entity);
    }
}
