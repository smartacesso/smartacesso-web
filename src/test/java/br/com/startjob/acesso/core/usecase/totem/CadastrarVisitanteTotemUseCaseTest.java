package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.parametro.Parametro;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.domain.totem.CadastroTotemInput;
import br.com.startjob.acesso.core.domain.totem.ResultadoCadastroTotem;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.StatusResultadoTotem;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.EmpresaGateway;
import br.com.startjob.acesso.core.gateway.NotificacaoAprovacaoTotemGateway;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CadastrarVisitanteTotemUseCaseTest {

    @Mock
    private PedestreGateway pedestreGateway;

    @Mock
    private EmpresaGateway empresaGateway;

    @Mock
    private RegraGateway regraGateway;

    @Mock
    private ParametroGateway parametroGateway;

    @Mock
    private CadastroExternoGateway cadastroExternoGateway;

    @Mock
    private NotificacaoAprovacaoTotemGateway notificacaoAprovacaoTotemGateway;

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;

    @Spy
    private SmartAcessoProperties properties = new SmartAcessoProperties();

    @Mock
    private DesktopSyncGateway desktopSyncGateway;

    @InjectMocks
    private CadastrarVisitanteTotemUseCase useCase;

    private Cliente cliente;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        cliente = Cliente.builder().id(10L).nome("Condomínio Central").build();
        usuario = Usuario.builder().id(1L).nome("Totem Portaria").cliente(cliente).build();
        properties.getTotem().setApprovalBaseUrl("https://app.smartacesso.com.br");
    }

    @Test
    @DisplayName("Empresa com autoatendimento liberado deve cadastrar novo visitante, criar regra padrão, repor crédito e gerar cartão automático")
    void deveCadastrarNovoVisitanteAutomaticamente() {
        Empresa empresa = Empresa.builder()
                .id(5L)
                .nome("StartJob")
                .cliente(cliente)
                .autoAtendimentoLiberado(true)
                .removido(false)
                .build();

        Regra regraPadrao = Regra.builder()
                .id(99L)
                .nome(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE)
                .tipo(TipoRegra.ACESSO_UNICO)
                .tipoPedestre(TipoPedestre.VISITANTE)
                .qtdeDeCreditos(1L)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));
        when(empresaGateway.findById(5L)).thenReturn(Optional.of(empresa));
        when(pedestreGateway.findByCpfAndCliente("12345678901", 10L)).thenReturn(Optional.empty());
        when(parametroGateway.findAllByCliente(10L)).thenReturn(List.of(
                Parametro.builder()
                        .nome(ParametroCatalogo.PREENCHER_CARTAO_AUTO.getNomePersistido())
                        .valor("true")
                        .build(),
                Parametro.builder()
                        .nome(ParametroCatalogo.ESCOLHER_QTDE_DIGITOS_CARTAO.getNomePersistido())
                        .valor("8")
                        .build(),
                Parametro.builder()
                        .nome(ParametroCatalogo.LOCAL_PADRAO_VISITANTE.getNomePersistido())
                        .valor("uuid-portaria-1")
                        .build(),
                Parametro.builder()
                        .nome(ParametroCatalogo.ENVIO_FACIAL.getNomePersistido())
                        .valor("true")
                        .build()
        ));
        when(regraGateway.findByNomeAndCliente(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE, 10L))
                .thenReturn(Optional.of(regraPadrao));
        when(pedestreGateway.existsAtivoByCartaoNormalizadoAndCliente(anyString(), eq(10L), isNull()))
                .thenReturn(false);
        when(pedestreGateway.save(any(Pedestre.class))).thenAnswer(inv -> {
            Pedestre p = inv.getArgument(0);
            p.setId(777L);
            return p;
        });

        CadastroTotemInput input = CadastroTotemInput.builder()
                .cpf("123.456.789-01")
                .nome("  Maria Visitante  ")
                .idEmpresa(5L)
                .observacoes("  Entrega de documento  ")
                .foto(new byte[]{1, 2, 3, 4})
                .build();

        ResultadoCadastroTotem resultado = useCase.execute(input);

        assertEquals(StatusResultadoTotem.APROVADO_AUTOMATICAMENTE, resultado.getStatus());
        assertEquals("Cadastro concluído com sucesso!", resultado.getMensagem());
        assertEquals(777L, resultado.getIdPedestre());
        assertNull(resultado.getIdSolicitacao());
        assertEquals("12345678901", resultado.getCpf());
        assertEquals("Maria Visitante", resultado.getNome());
        assertEquals(5L, resultado.getIdEmpresa());
        assertEquals("StartJob", resultado.getNomeEmpresa());

        ArgumentCaptor<Pedestre> captor = ArgumentCaptor.forClass(Pedestre.class);
        verify(pedestreGateway, times(1)).save(captor.capture());
        Pedestre salvo = captor.getValue();
        assertEquals(TipoPedestre.VISITANTE, salvo.getTipo());
        assertEquals(Status.ATIVO, salvo.getStatus());
        assertEquals("12345678901", salvo.getCpf());
        assertEquals("Maria Visitante", salvo.getNome());
        assertEquals("Entrega de documento", salvo.getObservacoes());
        assertNull(salvo.getEmpresa());
        assertEquals(5L, salvo.getEmpresaVisitadaRef().getId());
        assertEquals("StartJob", salvo.getEmpresaVisitada());
        assertEquals("uuid-portaria-1", salvo.getUuidLocal());
        assertNotNull(salvo.getCodigoCartaoAcesso());
        assertNotNull(salvo.getDataAlteracaoFoto());
        assertEquals(1, salvo.getRegras().size());
        assertEquals(1L, salvo.getRegras().get(0).getQtdeDeCreditos());
        assertEquals(1L, salvo.getRegras().get(0).getQtdeTotalDeCreditos());

        verifyNoInteractions(cadastroExternoGateway, notificacaoAprovacaoTotemGateway);
        verify(desktopSyncGateway, times(1)).notificarCadastroMelhorEsforco(salvo, true, true);
        verify(desktopSyncGateway, times(1)).notificarSyncImediato(10L);
    }

    @Test
    @DisplayName("Empresa com autoatendimento liberado deve atualizar visitante recorrente e repor crédito de entrada")
    void deveAtualizarVisitanteRecorrenteEReporCredito() {
        Empresa empresa = Empresa.builder()
                .id(5L)
                .nome("StartJob")
                .cliente(cliente)
                .autoAtendimentoLiberado(true)
                .removido(false)
                .build();

        Regra regraUnica = Regra.builder()
                .id(99L)
                .nome(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE)
                .tipo(TipoRegra.ACESSO_UNICO)
                .qtdeDeCreditos(1L)
                .build();

        PedestreRegra regraConsumida = PedestreRegra.builder()
                .id(300L)
                .regra(regraUnica)
                .qtdeDeCreditos(0L)
                .qtdeTotalDeCreditos(1L)
                .removido(false)
                .build();

        Pedestre visitanteExistente = Pedestre.builder()
                .id(200L)
                .nome("Maria Antiga")
                .cpf("12345678901")
                .tipo(TipoPedestre.VISITANTE)
                .status(Status.ATIVO)
                .codigoCartaoAcesso("99887766")
                .cliente(cliente)
                .regras(List.of(regraConsumida))
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));
        when(empresaGateway.findById(5L)).thenReturn(Optional.of(empresa));
        when(pedestreGateway.findByCpfAndCliente("12345678901", 10L)).thenReturn(Optional.of(visitanteExistente));
        when(parametroGateway.findAllByCliente(10L)).thenReturn(List.of());
        when(pedestreGateway.save(any(Pedestre.class))).thenAnswer(inv -> inv.getArgument(0));

        CadastroTotemInput input = CadastroTotemInput.builder()
                .cpf("12345678901")
                .nome("Maria Atualizada")
                .idEmpresa(5L)
                .foto(new byte[]{5, 6, 7})
                .build();

        ResultadoCadastroTotem resultado = useCase.execute(input);

        assertEquals(StatusResultadoTotem.APROVADO_AUTOMATICAMENTE, resultado.getStatus());
        assertEquals(200L, resultado.getIdPedestre());

        ArgumentCaptor<Pedestre> captor = ArgumentCaptor.forClass(Pedestre.class);
        verify(pedestreGateway).save(captor.capture());
        Pedestre salvo = captor.getValue();
        assertEquals(200L, salvo.getId());
        assertEquals("Maria Atualizada", salvo.getNome());
        assertEquals("99887766", salvo.getCodigoCartaoAcesso());
        assertEquals(1L, salvo.getRegras().get(0).getQtdeDeCreditos());
        assertEquals(1L, salvo.getRegras().get(0).getQtdeTotalDeCreditos());
        verifyNoInteractions(regraGateway);
    }

    @Test
    @DisplayName("Empresa SEM autoatendimento liberado deve gravar solicitação pendente em TB_CADASTRO_EXTERNO e notificar")
    void deveRegistrarSolicitacaoPendenteQuandoEmpresaExigeAprovacao() {
        Empresa empresa = Empresa.builder()
                .id(6L)
                .nome("Empresa Restrita")
                .celular("11999998888")
                .telefone("1133334444")
                .cliente(cliente)
                .autoAtendimentoLiberado(false)
                .removido(false)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));
        when(empresaGateway.findById(6L)).thenReturn(Optional.of(empresa));
        when(pedestreGateway.findByCpfAndCliente("12345678901", 10L)).thenReturn(Optional.empty());
        when(parametroGateway.findAllByCliente(10L)).thenReturn(List.of(
                Parametro.builder()
                        .nome(ParametroCatalogo.DIAS_VALIDADE_LINK_CADASTRO_FACIAL_EXTERNO.getNomePersistido())
                        .valor("5")
                        .build()
        ));
        when(cadastroExternoGateway.save(any(CadastroExterno.class))).thenAnswer(inv -> {
            CadastroExterno c = inv.getArgument(0);
            c.setId(500L);
            return c;
        });

        CadastroTotemInput input = CadastroTotemInput.builder()
                .cpf("123.456.789-01")
                .nome("Pedro Visitante")
                .idEmpresa(6L)
                .observacoes("Reunião comercial")
                .foto(new byte[]{9, 8, 7})
                .build();

        ResultadoCadastroTotem resultado = useCase.execute(input);

        assertEquals(StatusResultadoTotem.AGUARDANDO_APROVACAO, resultado.getStatus());
        assertEquals("Cadastro enviado. Aguarde a aprovação da empresa visitada.", resultado.getMensagem());
        assertEquals(500L, resultado.getIdSolicitacao());
        assertNull(resultado.getIdPedestre());
        assertEquals("12345678901", resultado.getCpf());
        assertEquals("Pedro Visitante", resultado.getNome());

        ArgumentCaptor<CadastroExterno> cadCaptor = ArgumentCaptor.forClass(CadastroExterno.class);
        verify(cadastroExternoGateway, times(1)).save(cadCaptor.capture());
        CadastroExterno salvo = cadCaptor.getValue();
        assertEquals(TipoCadastroExterno.TOTEM_VISITANTE, salvo.getTipo());
        assertEquals(StatusCadastroExterno.AGUARDANDO_APROVACAO, salvo.getStatusCadastroExterno());
        assertEquals("12345678901", salvo.getCpfVisitante());
        assertEquals("Pedro Visitante", salvo.getNomeVisitante());
        assertEquals("Reunião comercial", salvo.getObservacaoTotem());
        assertNull(salvo.getPedestre());
        assertNotNull(salvo.getToken());
        assertTrue(salvo.getToken() > System.currentTimeMillis());
        assertNotNull(salvo.getPrimeiraFoto());

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(notificacaoAprovacaoTotemGateway, times(1))
                .enviarLinkAprovacao(eq(salvo), urlCaptor.capture(), eq("11999998888"));
        assertTrue(urlCaptor.getValue().startsWith("https://app.smartacesso.com.br/aprovacao-totem?cliente=10&token="));

        verify(pedestreGateway, never()).save(any());
        verifyNoInteractions(desktopSyncGateway);
    }

    @Test
    @DisplayName("Deve bloquear cadastro quando CPF pertence a colaborador")
    void deveBloquearQuandoCpfPertenceAColaborador() {
        Empresa empresa = Empresa.builder()
                .id(5L)
                .nome("StartJob")
                .cliente(cliente)
                .autoAtendimentoLiberado(true)
                .removido(false)
                .build();

        Pedestre colaborador = Pedestre.builder()
                .id(100L)
                .nome("João Funcionário")
                .cpf("12345678901")
                .tipo(TipoPedestre.PEDESTRE)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));
        when(empresaGateway.findById(5L)).thenReturn(Optional.of(empresa));
        when(pedestreGateway.findByCpfAndCliente("12345678901", 10L)).thenReturn(Optional.of(colaborador));

        CadastroTotemInput input = CadastroTotemInput.builder()
                .cpf("12345678901")
                .nome("João Funcionário")
                .idEmpresa(5L)
                .foto(new byte[]{1, 2, 3})
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(input));
        assertEquals("Liberado apenas para visitantes.", ex.getMessage());
        verify(pedestreGateway, never()).save(any());
        verify(cadastroExternoGateway, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando empresa pertence a outro cliente")
    void deveBloquearEmpresaDeOutroCliente() {
        Empresa empresaOutroCliente = Empresa.builder()
                .id(5L)
                .nome("Outra Empresa")
                .cliente(Cliente.builder().id(999L).build())
                .removido(false)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));
        when(empresaGateway.findById(5L)).thenReturn(Optional.of(empresaOutroCliente));

        CadastroTotemInput input = CadastroTotemInput.builder()
                .cpf("12345678901")
                .nome("Visitante")
                .idEmpresa(5L)
                .foto(new byte[]{1, 2, 3})
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(input));
        assertEquals("A empresa não pertence ao seu cliente.", ex.getMessage());
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando foto não informada")
    void deveBloquearQuandoSemFoto() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));

        CadastroTotemInput input = CadastroTotemInput.builder()
                .cpf("12345678901")
                .nome("Visitante")
                .idEmpresa(5L)
                .foto(new byte[0])
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(input));
        assertEquals("Capture a foto antes de concluir.", ex.getMessage());
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário não possui permissão TOTEM_AUTO_VER")
    void deveBloquearQuandoSemPermissao() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario)).thenReturn(Set.of());

        CadastroTotemInput input = CadastroTotemInput.builder()
                .cpf("12345678901")
                .nome("Visitante")
                .idEmpresa(5L)
                .foto(new byte[]{1, 2})
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(input));
        assertEquals("Você não possui permissão para cadastrar visitantes pelo totem.", ex.getMessage());
    }
}
