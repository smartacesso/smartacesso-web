package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.desktop.ResultadoSyncDesktop;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.parametro.Parametro;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.StatusDecisaoTotem;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.EmpresaGateway;
import br.com.startjob.acesso.core.gateway.ParametroGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.RegraGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import br.com.startjob.acesso.core.usecase.pedestre.SalvarPedestreUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AprovarSolicitacaoTotemUseCaseTest {

    @Mock
    private CadastroExternoGateway cadastroExternoGateway;

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;

    @Mock
    private PedestreGateway pedestreGateway;

    @Mock
    private EmpresaGateway empresaGateway;

    @Mock
    private RegraGateway regraGateway;

    @Mock
    private ParametroGateway parametroGateway;

    @Mock
    private DesktopSyncGateway desktopSyncGateway;

    private ProcessarAprovacaoTotemUseCase processarAprovacaoTotemUseCase;
    private AprovarSolicitacaoTotemUseCase useCase;

    private Cliente cliente;
    private Usuario usuarioLogado;
    private Empresa empresa;

    @BeforeEach
    void setUp() {
        processarAprovacaoTotemUseCase = new ProcessarAprovacaoTotemUseCase(
                pedestreGateway,
                empresaGateway,
                regraGateway,
                parametroGateway,
                cadastroExternoGateway,
                desktopSyncGateway
        );
        useCase = new AprovarSolicitacaoTotemUseCase(
                cadastroExternoGateway,
                usuarioGateway,
                webPermissaoUseCase,
                processarAprovacaoTotemUseCase
        );

        cliente = Cliente.builder().id(1L).nome("Condomínio Teste").build();
        usuarioLogado = Usuario.builder().id(10L).nome("Operador Portaria").cliente(cliente).build();
        empresa = Empresa.builder().id(5L).nome("Empresa Alfa").cliente(cliente).removido(false).build();
    }

    @Test
    @DisplayName("Deve aprovar novo visitante sem facial com desktop offline, criando regra padrão, cartão=CPF e limpando token")
    void deveAprovarNovoVisitanteSemFacialComDesktopOffline() {
        byte[] foto = new byte[]{1, 2, 3, 4};
        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(100L)
                .cliente(cliente)
                .empresa(Empresa.builder().id(5L).nome("Empresa Alfa").build())
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .cpfVisitante("123.456.789-01")
                .nomeVisitante("  Maria Visitante  ")
                .observacaoTotem("  Reunião comercial  ")
                .primeiraFoto(foto)
                .token(999999999L)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));
        when(cadastroExternoGateway.findTotemByIdAndCliente(100L, 1L)).thenReturn(Optional.of(solicitacao));
        when(pedestreGateway.findByCpfAndCliente("12345678901", 1L)).thenReturn(Optional.empty());
        when(parametroGateway.findAllByCliente(1L)).thenReturn(List.of(
                Parametro.builder().nome(ParametroCatalogo.ENVIO_FACIAL.getNomePersistido()).valor("false").build(),
                Parametro.builder().nome(ParametroCatalogo.LOCAL_PADRAO_VISITANTE.getNomePersistido()).valor("uuid-portaria-1").build()
        ));
        when(empresaGateway.findById(5L)).thenReturn(Optional.of(empresa));
        when(regraGateway.findByNomeAndCliente(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE, 1L))
                .thenReturn(Optional.empty());
        when(regraGateway.save(any(Regra.class))).thenAnswer(inv -> {
            Regra r = inv.getArgument(0);
            r.setId(77L);
            return r;
        });
        when(pedestreGateway.save(any(Pedestre.class))).thenAnswer(inv -> {
            Pedestre p = inv.getArgument(0);
            p.setId(500L);
            return p;
        });
        when(desktopSyncGateway.notificarCadastroAguardandoFacial(any(Pedestre.class), eq(false), eq(false)))
                .thenReturn(ResultadoSyncDesktop.desconectado());
        when(cadastroExternoGateway.save(any(CadastroExterno.class))).thenAnswer(inv -> inv.getArgument(0));

        ResultadoDecisaoTotem resultado = useCase.execute(100L);

        assertEquals(StatusDecisaoTotem.APROVADO, resultado.getStatus());
        assertEquals("Visitante aprovado e liberado com sucesso.", resultado.getMensagem());
        assertEquals(100L, resultado.getIdSolicitacao());
        assertEquals(500L, resultado.getIdPedestre());
        assertEquals("Maria Visitante", resultado.getNomeVisitante());
        assertEquals("12345678901", resultado.getCpfVisitante());
        assertEquals(5L, resultado.getIdEmpresa());
        assertEquals("Empresa Alfa", resultado.getNomeEmpresa());

        ArgumentCaptor<Pedestre> pedestreCaptor = ArgumentCaptor.forClass(Pedestre.class);
        verify(pedestreGateway).save(pedestreCaptor.capture());
        Pedestre salvo = pedestreCaptor.getValue();
        assertEquals(TipoPedestre.VISITANTE, salvo.getTipo());
        assertEquals(Status.ATIVO, salvo.getStatus());
        assertEquals("12345678901", salvo.getCpf());
        assertEquals("12345678901", salvo.getCodigoCartaoAcesso());
        assertEquals("Maria Visitante", salvo.getNome());
        assertEquals("Reunião comercial", salvo.getObservacoes());
        assertArrayEquals(foto, salvo.getFoto());
        assertNotNull(salvo.getDataAlteracaoFoto());
        assertEquals("uuid-portaria-1", salvo.getUuidLocal());
        assertEquals("Empresa Alfa", salvo.getEmpresaVisitada());
        assertEquals(5L, salvo.getEmpresaVisitadaRef().getId());
        assertSame(usuarioLogado, salvo.getUsuario());
        assertEquals(Boolean.FALSE, salvo.getRemovido());
        assertEquals(Boolean.FALSE, salvo.getSempreLiberado());
        assertEquals(Boolean.FALSE, salvo.getHabilitarTeclado());
        assertEquals(Boolean.FALSE, salvo.getCadastroFacialObrigatorio());
        assertEquals(Boolean.FALSE, salvo.getEnviaSmsAoPassarNaCatraca());
        assertNotNull(salvo.getRegras());
        assertEquals(1, salvo.getRegras().size());
        assertEquals(1L, salvo.getRegras().get(0).getQtdeDeCreditos());
        assertEquals(1L, salvo.getRegras().get(0).getQtdeTotalDeCreditos());
        assertEquals(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE, salvo.getRegras().get(0).getRegra().getNome());

        ArgumentCaptor<CadastroExterno> solCaptor = ArgumentCaptor.forClass(CadastroExterno.class);
        verify(cadastroExternoGateway).save(solCaptor.capture());
        CadastroExterno solAtualizada = solCaptor.getValue();
        assertEquals(StatusCadastroExterno.APROVADO, solAtualizada.getStatusCadastroExterno());
        assertEquals(500L, solAtualizada.getPedestre().getId());
        assertNotNull(solAtualizada.getDataDecisao());
        assertNotNull(solAtualizada.getDataCadastroDaFace());
        assertNull(solAtualizada.getToken());

        InOrder inOrder = inOrder(pedestreGateway, desktopSyncGateway, cadastroExternoGateway);
        inOrder.verify(pedestreGateway).save(any(Pedestre.class));
        inOrder.verify(desktopSyncGateway).notificarCadastroAguardandoFacial(any(Pedestre.class), eq(false), eq(false));
        inOrder.verify(cadastroExternoGateway).save(any(CadastroExterno.class));
    }

    @Test
    @DisplayName("Deve aprovar visitante recorrente preservando cartão existente e repondo crédito de entrada")
    void deveAprovarVisitanteRecorrenteRepondoCredito() {
        Regra regraExistente = Regra.builder()
                .id(30L)
                .nome(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE)
                .tipo(TipoRegra.ACESSO_UNICO)
                .qtdeDeCreditos(1L)
                .build();
        PedestreRegra pedestreRegraZerada = PedestreRegra.builder()
                .id(31L)
                .regra(regraExistente)
                .qtdeDeCreditos(0L)
                .qtdeTotalDeCreditos(1L)
                .removido(false)
                .build();
        Pedestre visitanteExistente = Pedestre.builder()
                .id(250L)
                .tipo(TipoPedestre.VISITANTE)
                .status(Status.ATIVO)
                .cliente(cliente)
                .cpf("22233344455")
                .nome("Nome Antigo")
                .codigoCartaoAcesso("9876543210")
                .regras(List.of(pedestreRegraZerada))
                .build();

        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(101L)
                .cliente(cliente)
                .empresa(empresa)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .cpfVisitante("22233344455")
                .nomeVisitante("Visitante Recorrente")
                .observacaoTotem("Retorno")
                .token(888888L)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));
        when(cadastroExternoGateway.findTotemByIdAndCliente(101L, 1L)).thenReturn(Optional.of(solicitacao));
        when(pedestreGateway.findByCpfAndCliente("22233344455", 1L)).thenReturn(Optional.of(visitanteExistente));
        when(parametroGateway.findAllByCliente(1L)).thenReturn(List.of());
        when(empresaGateway.findById(5L)).thenReturn(Optional.of(empresa));
        when(pedestreGateway.save(any(Pedestre.class))).thenAnswer(inv -> inv.getArgument(0));
        when(desktopSyncGateway.notificarCadastroAguardandoFacial(any(Pedestre.class), eq(false), eq(false)))
                .thenReturn(ResultadoSyncDesktop.ok());
        when(cadastroExternoGateway.save(any(CadastroExterno.class))).thenAnswer(inv -> inv.getArgument(0));

        ResultadoDecisaoTotem resultado = useCase.execute(101L);

        assertEquals(StatusDecisaoTotem.APROVADO, resultado.getStatus());
        assertEquals(250L, resultado.getIdPedestre());
        assertEquals("9876543210", visitanteExistente.getCodigoCartaoAcesso());
        assertEquals(1L, pedestreRegraZerada.getQtdeDeCreditos());
        assertEquals(1L, pedestreRegraZerada.getQtdeTotalDeCreditos());
        verify(regraGateway, never()).findByNomeAndCliente(any(), any());
        verify(regraGateway, never()).save(any());
    }

    @Test
    @DisplayName("Deve aprovar quando ENVIO_FACIAL=true e ACK do desktop retornar OK")
    void deveAprovarComEnvioFacialAtivoEAckOk() {
        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(102L)
                .cliente(cliente)
                .empresa(empresa)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .cpfVisitante("33344455566")
                .nomeVisitante("Visitante Facial OK")
                .primeiraFoto(new byte[]{9, 8, 7})
                .token(777777L)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));
        when(cadastroExternoGateway.findTotemByIdAndCliente(102L, 1L)).thenReturn(Optional.of(solicitacao));
        when(pedestreGateway.findByCpfAndCliente("33344455566", 1L)).thenReturn(Optional.empty());
        when(parametroGateway.findAllByCliente(1L)).thenReturn(List.of(
                Parametro.builder().nome(ParametroCatalogo.ENVIO_FACIAL.getNomePersistido()).valor("true").build()
        ));
        when(empresaGateway.findById(5L)).thenReturn(Optional.of(empresa));
        when(regraGateway.findByNomeAndCliente(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE, 1L))
                .thenReturn(Optional.of(Regra.builder().id(12L).nome(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE).tipo(TipoRegra.ACESSO_UNICO).build()));
        when(pedestreGateway.save(any(Pedestre.class))).thenAnswer(inv -> {
            Pedestre p = inv.getArgument(0);
            p.setId(600L);
            return p;
        });
        when(desktopSyncGateway.notificarCadastroAguardandoFacial(any(Pedestre.class), eq(true), eq(false)))
                .thenReturn(ResultadoSyncDesktop.ok());
        when(cadastroExternoGateway.save(any(CadastroExterno.class))).thenAnswer(inv -> inv.getArgument(0));

        ResultadoDecisaoTotem resultado = useCase.execute(102L);

        assertEquals(StatusDecisaoTotem.APROVADO, resultado.getStatus());
        assertEquals("Visitante aprovado e liberado com sucesso.", resultado.getMensagem());
        assertEquals(StatusCadastroExterno.APROVADO, solicitacao.getStatusCadastroExterno());
        assertNull(solicitacao.getToken());
        assertNotNull(solicitacao.getDataDecisao());
        assertNotNull(solicitacao.getDataCadastroDaFace());
    }

    @Test
    @DisplayName("Deve manter solicitação pendente com [Facial pendente] e retornar PENDENTE_FACIAL quando ENVIO_FACIAL=true falhar")
    void deveManterPendenteQuandoEnvioFacialFalhar() {
        String observacaoLonga = "A".repeat(460);
        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(103L)
                .cliente(cliente)
                .empresa(empresa)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .cpfVisitante("44455566677")
                .nomeVisitante("Visitante Facial Falhou")
                .observacaoTotem(observacaoLonga)
                .primeiraFoto(new byte[]{5, 4, 3})
                .token(666666L)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));
        when(cadastroExternoGateway.findTotemByIdAndCliente(103L, 1L)).thenReturn(Optional.of(solicitacao));
        when(pedestreGateway.findByCpfAndCliente("44455566677", 1L)).thenReturn(Optional.empty());
        when(parametroGateway.findAllByCliente(1L)).thenReturn(List.of(
                Parametro.builder().nome(ParametroCatalogo.ENVIO_FACIAL.getNomePersistido()).valor("true").build()
        ));
        when(empresaGateway.findById(5L)).thenReturn(Optional.of(empresa));
        when(regraGateway.findByNomeAndCliente(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE, 1L))
                .thenReturn(Optional.of(Regra.builder().id(12L).nome(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE).tipo(TipoRegra.ACESSO_UNICO).build()));
        when(pedestreGateway.save(any(Pedestre.class))).thenAnswer(inv -> {
            Pedestre p = inv.getArgument(0);
            p.setId(700L);
            return p;
        });
        when(desktopSyncGateway.notificarCadastroAguardandoFacial(any(Pedestre.class), eq(true), eq(false)))
                .thenReturn(ResultadoSyncDesktop.desconectado());
        when(cadastroExternoGateway.save(any(CadastroExterno.class))).thenAnswer(inv -> inv.getArgument(0));

        ResultadoDecisaoTotem resultado = useCase.execute(103L);

        assertEquals(StatusDecisaoTotem.PENDENTE_FACIAL, resultado.getStatus());
        assertEquals("Visitante gravado, mas o envio facial falhou. A solicitação permanece pendente.", resultado.getMensagem());
        assertEquals(700L, resultado.getIdPedestre());
        assertEquals(103L, resultado.getIdSolicitacao());

        assertEquals(StatusCadastroExterno.AGUARDANDO_APROVACAO, solicitacao.getStatusCadastroExterno());
        assertEquals(700L, solicitacao.getPedestre().getId());
        assertEquals(666666L, solicitacao.getToken());
        assertNull(solicitacao.getDataDecisao());
        assertTrue(solicitacao.getObservacaoTotem().contains("[Facial pendente] Falha ao enviar aos equipamentos faciais — tente aprovar novamente."));
        assertTrue(solicitacao.getObservacaoTotem().length() <= 500);
        verify(pedestreGateway, times(1)).save(any(Pedestre.class));
        verify(cadastroExternoGateway, times(1)).save(solicitacao);
    }

    @Test
    @DisplayName("Deve bloquear quando CPF da solicitação pertence a um colaborador")
    void deveBloquearQuandoCpfPertenceAColaborador() {
        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(104L)
                .cliente(cliente)
                .empresa(empresa)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .cpfVisitante("55566677788")
                .nomeVisitante("Colaborador")
                .build();

        Pedestre colaborador = Pedestre.builder()
                .id(90L)
                .tipo(TipoPedestre.PEDESTRE)
                .cpf("55566677788")
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));
        when(cadastroExternoGateway.findTotemByIdAndCliente(104L, 1L)).thenReturn(Optional.of(solicitacao));
        when(pedestreGateway.findByCpfAndCliente("55566677788", 1L)).thenReturn(Optional.of(colaborador));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(104L));
        assertEquals("CPF pertence a colaborador, não visitante.", ex.getMessage());
        verify(pedestreGateway, never()).save(any());
        verify(cadastroExternoGateway, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar erro quando solicitação não for encontrada")
    void deveLancarErroQuandoSolicitacaoNaoEncontrada() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));
        when(cadastroExternoGateway.findTotemByIdAndCliente(999L, 1L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(999L));
        assertEquals("Solicitação não encontrada ou já decidida.", ex.getMessage());
    }

    @Test
    @DisplayName("Deve lançar erro quando solicitação já estiver decidida")
    void deveLancarErroQuandoSolicitacaoJaDecidida() {
        CadastroExterno jaAprovada = CadastroExterno.builder()
                .id(105L)
                .cliente(cliente)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.APROVADO)
                .cpfVisitante("11122233344")
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));
        when(cadastroExternoGateway.findTotemByIdAndCliente(105L, 1L)).thenReturn(Optional.of(jaAprovada));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(105L));
        assertEquals("Solicitação não encontrada ou já decidida.", ex.getMessage());
    }

    @Test
    @DisplayName("Deve lançar erro quando usuário não possuir permissão APROVACAO_TOTEM_EDITAR")
    void deveLancarErroSemPermissaoEditar() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_VER.getCodigo()));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(100L));
        assertEquals("Você não possui permissão para aprovar solicitações do totem.", ex.getMessage());
        verify(cadastroExternoGateway, never()).findTotemByIdAndCliente(any(), any());
    }

    @Test
    @DisplayName("ProcessarAprovacaoTotemUseCase deve suportar usuarioAprovador nulo para aprovação pública por token")
    void devePermitirAprovacaoSemUsuarioAprovador() {
        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(106L)
                .cliente(cliente)
                .empresa(empresa)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .cpfVisitante("66677788899")
                .nomeVisitante("Visitante Link Público")
                .token(123456L)
                .build();

        when(pedestreGateway.findByCpfAndCliente("66677788899", 1L)).thenReturn(Optional.empty());
        when(parametroGateway.findAllByCliente(1L)).thenReturn(List.of());
        when(empresaGateway.findById(5L)).thenReturn(Optional.of(empresa));
        when(regraGateway.findByNomeAndCliente(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE, 1L))
                .thenReturn(Optional.of(Regra.builder().id(12L).nome(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE).tipo(TipoRegra.ACESSO_UNICO).build()));
        when(pedestreGateway.save(any(Pedestre.class))).thenAnswer(inv -> {
            Pedestre p = inv.getArgument(0);
            p.setId(800L);
            return p;
        });
        when(desktopSyncGateway.notificarCadastroAguardandoFacial(any(Pedestre.class), eq(false), eq(false)))
                .thenReturn(ResultadoSyncDesktop.desconectado());
        when(cadastroExternoGateway.save(any(CadastroExterno.class))).thenAnswer(inv -> inv.getArgument(0));

        ResultadoDecisaoTotem resultado = processarAprovacaoTotemUseCase.execute(solicitacao, null);

        assertEquals(StatusDecisaoTotem.APROVADO, resultado.getStatus());
        ArgumentCaptor<Pedestre> captor = ArgumentCaptor.forClass(Pedestre.class);
        verify(pedestreGateway).save(captor.capture());
        assertNull(captor.getValue().getUsuario());
    }
}
