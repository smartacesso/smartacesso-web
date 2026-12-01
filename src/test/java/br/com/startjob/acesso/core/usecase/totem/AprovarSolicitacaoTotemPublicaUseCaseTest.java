package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.StatusDecisaoTotem;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AprovarSolicitacaoTotemPublicaUseCaseTest {

    @Mock
    private CadastroExternoGateway cadastroExternoGateway;

    @Mock
    private ProcessarAprovacaoTotemUseCase processarAprovacaoTotemUseCase;

    @InjectMocks
    private AprovarSolicitacaoTotemPublicaUseCase useCase;

    @Test
    @DisplayName("Deve aprovar solicitação pendente delegando para ProcessarAprovacaoTotemUseCase com usuário nulo")
    void deveAprovarSolicitacaoDelegandoComUsuarioNulo() {
        Long idCliente = 1L;
        Long tokenValido = System.currentTimeMillis() + 60_000L;

        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(15L)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .token(tokenValido)
                .nomeVisitante("Maria Visitante")
                .cpfVisitante("12345678901")
                .empresa(Empresa.builder().id(5L).nome("Empresa Alfa").build())
                .build();

        ResultadoDecisaoTotem esperado = ResultadoDecisaoTotem.builder()
                .status(StatusDecisaoTotem.APROVADO)
                .mensagem("Visitante aprovado e liberado com sucesso.")
                .idSolicitacao(15L)
                .idPedestre(100L)
                .nomeVisitante("Maria Visitante")
                .cpfVisitante("12345678901")
                .idEmpresa(5L)
                .nomeEmpresa("Empresa Alfa")
                .build();

        when(cadastroExternoGateway.findTotemPendenteByClienteAndToken(idCliente, tokenValido))
                .thenReturn(Optional.of(solicitacao));
        when(processarAprovacaoTotemUseCase.execute(solicitacao, null)).thenReturn(esperado);

        ResultadoDecisaoTotem resultado = useCase.execute(idCliente, tokenValido);

        assertNotNull(resultado);
        assertSame(esperado, resultado);
        verify(cadastroExternoGateway).findTotemPendenteByClienteAndToken(idCliente, tokenValido);
        verify(processarAprovacaoTotemUseCase).execute(solicitacao, null);
    }

    @Test
    @DisplayName("Deve lançar BusinessException sem consultar gateway quando token estiver expirado")
    void deveLancarExcecaoQuandoTokenExpirado() {
        Long idCliente = 1L;
        Long tokenExpirado = System.currentTimeMillis() - 1_000L;

        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(idCliente, tokenExpirado));

        assertEquals("Link expirado ou solicitação já decidida.", ex.getMessage());
        verifyNoInteractions(cadastroExternoGateway, processarAprovacaoTotemUseCase);
    }

    @Test
    @DisplayName("Deve lançar BusinessException sem consultar gateway quando token for nulo")
    void deveLancarExcecaoQuandoTokenNulo() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(1L, null));

        assertEquals("Link expirado ou solicitação já decidida.", ex.getMessage());
        verifyNoInteractions(cadastroExternoGateway, processarAprovacaoTotemUseCase);
    }

    @Test
    @DisplayName("Deve lançar BusinessException sem consultar gateway quando cliente for nulo")
    void deveLancarExcecaoQuandoClienteNulo() {
        Long tokenValido = System.currentTimeMillis() + 60_000L;

        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(null, tokenValido));

        assertEquals("Link expirado ou solicitação já decidida.", ex.getMessage());
        verifyNoInteractions(cadastroExternoGateway, processarAprovacaoTotemUseCase);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando solicitação não for encontrada para cliente e token")
    void deveLancarExcecaoQuandoSolicitacaoNaoEncontrada() {
        Long idCliente = 1L;
        Long tokenValido = System.currentTimeMillis() + 60_000L;

        when(cadastroExternoGateway.findTotemPendenteByClienteAndToken(idCliente, tokenValido))
                .thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(idCliente, tokenValido));

        assertEquals("Link expirado ou solicitação já decidida.", ex.getMessage());
        verify(cadastroExternoGateway).findTotemPendenteByClienteAndToken(idCliente, tokenValido);
        verifyNoInteractions(processarAprovacaoTotemUseCase);
    }
}
