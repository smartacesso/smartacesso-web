package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.StatusDecisaoTotem;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecusarSolicitacaoTotemUseCaseTest {

    @Mock
    private CadastroExternoGateway cadastroExternoGateway;

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;

    private ProcessarRecusaTotemUseCase processarRecusaTotemUseCase;
    private RecusarSolicitacaoTotemUseCase useCase;

    private Cliente cliente;
    private Usuario usuarioLogado;
    private Empresa empresa;

    @BeforeEach
    void setUp() {
        processarRecusaTotemUseCase = new ProcessarRecusaTotemUseCase(cadastroExternoGateway);
        useCase = new RecusarSolicitacaoTotemUseCase(
                cadastroExternoGateway,
                usuarioGateway,
                webPermissaoUseCase,
                processarRecusaTotemUseCase
        );

        cliente = Cliente.builder().id(1L).nome("Condomínio Teste").build();
        usuarioLogado = Usuario.builder().id(10L).nome("Operador Portaria").cliente(cliente).build();
        empresa = Empresa.builder().id(5L).nome("Empresa Alfa").cliente(cliente).removido(false).build();
    }

    @Test
    @DisplayName("Deve recusar solicitação pendente gravando RECUSADO, motivoRecusa com trim, dataDecisao e token=null")
    void deveRecusarSolicitacaoComSucesso() {
        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(100L)
                .cliente(cliente)
                .empresa(empresa)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .cpfVisitante("12345678901")
                .nomeVisitante("Maria Visitante")
                .token(999999999L)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));
        when(cadastroExternoGateway.findTotemByIdAndCliente(100L, 1L)).thenReturn(Optional.of(solicitacao));
        when(cadastroExternoGateway.save(any(CadastroExterno.class))).thenAnswer(inv -> inv.getArgument(0));

        ResultadoDecisaoTotem resultado = useCase.execute(100L, "  Visita não agendada.  ");

        assertEquals(StatusDecisaoTotem.RECUSADO, resultado.getStatus());
        assertEquals("Solicitação recusada.", resultado.getMensagem());
        assertEquals(100L, resultado.getIdSolicitacao());
        assertNull(resultado.getIdPedestre());
        assertEquals("Maria Visitante", resultado.getNomeVisitante());
        assertEquals("12345678901", resultado.getCpfVisitante());
        assertEquals(5L, resultado.getIdEmpresa());
        assertEquals("Empresa Alfa", resultado.getNomeEmpresa());

        ArgumentCaptor<CadastroExterno> captor = ArgumentCaptor.forClass(CadastroExterno.class);
        verify(cadastroExternoGateway, times(1)).save(captor.capture());
        CadastroExterno salva = captor.getValue();
        assertEquals(StatusCadastroExterno.RECUSADO, salva.getStatusCadastroExterno());
        assertEquals("Visita não agendada.", salva.getMotivoRecusa());
        assertNotNull(salva.getDataDecisao());
        assertNull(salva.getToken());
        assertNull(salva.getPedestre());
    }

    @Test
    @DisplayName("Deve preservar idPedestre no retorno quando solicitação recusada já tinha pedestre vinculado")
    void devePreservarIdPedestreQuandoExistenteNaSolicitacao() {
        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(101L)
                .cliente(cliente)
                .empresa(empresa)
                .pedestre(Pedestre.builder().id(88L).build())
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .cpfVisitante("22233344455")
                .nomeVisitante("João Visitante")
                .token(123456L)
                .build();

        when(cadastroExternoGateway.save(any(CadastroExterno.class))).thenAnswer(inv -> inv.getArgument(0));

        ResultadoDecisaoTotem resultado = processarRecusaTotemUseCase.execute(solicitacao, "Entrada cancelada");

        assertEquals(StatusDecisaoTotem.RECUSADO, resultado.getStatus());
        assertEquals(88L, resultado.getIdPedestre());
        assertEquals("Entrada cancelada", solicitacao.getMotivoRecusa());
        assertNull(solicitacao.getToken());
        assertNotNull(solicitacao.getDataDecisao());
    }

    @Test
    @DisplayName("Deve lançar erro quando motivo da recusa for vazio, em branco ou nulo")
    void deveLancarErroQuandoMotivoVazio() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));

        BusinessException exBlank = assertThrows(BusinessException.class, () -> useCase.execute(100L, "   "));
        assertEquals("Informe o motivo da recusa.", exBlank.getMessage());

        BusinessException exNull = assertThrows(BusinessException.class, () -> useCase.execute(100L, null));
        assertEquals("Informe o motivo da recusa.", exNull.getMessage());

        verify(cadastroExternoGateway, never()).findTotemByIdAndCliente(any(), any());
        verify(cadastroExternoGateway, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar erro quando motivo da recusa ultrapassar 500 caracteres")
    void deveLancarErroQuandoMotivoMaiorQue500Caracteres() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));

        String motivoLongo = "A".repeat(501);
        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(100L, motivoLongo));
        assertEquals("Motivo da recusa deve ter no máximo 500 caracteres.", ex.getMessage());

        verify(cadastroExternoGateway, never()).findTotemByIdAndCliente(any(), any());
        verify(cadastroExternoGateway, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar erro quando solicitação não for encontrada")
    void deveLancarErroQuandoSolicitacaoNaoEncontrada() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));
        when(cadastroExternoGateway.findTotemByIdAndCliente(999L, 1L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(999L, "Não autorizado"));
        assertEquals("Solicitação não encontrada ou já decidida.", ex.getMessage());
        verify(cadastroExternoGateway, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar erro quando solicitação já estiver decidida")
    void deveLancarErroQuandoSolicitacaoJaDecidida() {
        CadastroExterno jaRecusada = CadastroExterno.builder()
                .id(105L)
                .cliente(cliente)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.RECUSADO)
                .cpfVisitante("11122233344")
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo()));
        when(cadastroExternoGateway.findTotemByIdAndCliente(105L, 1L)).thenReturn(Optional.of(jaRecusada));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(105L, "Tentativa duplicada"));
        assertEquals("Solicitação não encontrada ou já decidida.", ex.getMessage());
        verify(cadastroExternoGateway, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar erro quando usuário não possuir permissão APROVACAO_TOTEM_EDITAR")
    void deveLancarErroSemPermissaoEditar() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioLogado));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado))
                .thenReturn(Set.of(WebPermissao.APROVACAO_TOTEM_VER.getCodigo()));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(100L, "Sem autorização"));
        assertEquals("Você não possui permissão para recusar solicitações do totem.", ex.getMessage());
        verify(cadastroExternoGateway, never()).findTotemByIdAndCliente(any(), any());
        verify(cadastroExternoGateway, never()).save(any());
    }
}
