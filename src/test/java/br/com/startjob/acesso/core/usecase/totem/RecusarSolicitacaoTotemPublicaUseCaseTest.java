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
class RecusarSolicitacaoTotemPublicaUseCaseTest {

    @Mock
    private CadastroExternoGateway cadastroExternoGateway;

    @Mock
    private ProcessarRecusaTotemUseCase processarRecusaTotemUseCase;

    @InjectMocks
    private RecusarSolicitacaoTotemPublicaUseCase useCase;

    @Test
    @DisplayName("Deve recusar solicitação pendente delegando para ProcessarRecusaTotemUseCase")
    void deveRecusarSolicitacaoDelegandoParaProcessarRecusa() {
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
                .status(StatusDecisaoTotem.RECUSADO)
                .mensagem("Solicitação recusada.")
                .idSolicitacao(15L)
                .nomeVisitante("Maria Visitante")
                .cpfVisitante("12345678901")
                .idEmpresa(5L)
                .nomeEmpresa("Empresa Alfa")
                .build();

        when(cadastroExternoGateway.findTotemPendenteByClienteAndToken(idCliente, tokenValido))
                .thenReturn(Optional.of(solicitacao));
        when(processarRecusaTotemUseCase.execute(solicitacao, "Visita não agendada."))
                .thenReturn(esperado);

        ResultadoDecisaoTotem resultado = useCase.execute(idCliente, tokenValido, "  Visita não agendada.  ");

        assertNotNull(resultado);
        assertSame(esperado, resultado);
        verify(cadastroExternoGateway).findTotemPendenteByClienteAndToken(idCliente, tokenValido);
        verify(processarRecusaTotemUseCase).execute(solicitacao, "Visita não agendada.");
    }

    @Test
    @DisplayName("Deve lançar BusinessException sem consultar gateway quando motivo da recusa for vazio, em branco ou nulo")
    void deveLancarExcecaoQuandoMotivoVazioOuNulo() {
        Long tokenValido = System.currentTimeMillis() + 60_000L;

        BusinessException exNull = assertThrows(BusinessException.class,
                () -> useCase.execute(1L, tokenValido, null));
        assertEquals("Informe o motivo da recusa.", exNull.getMessage());

        BusinessException exEmpty = assertThrows(BusinessException.class,
                () -> useCase.execute(1L, tokenValido, ""));
        assertEquals("Informe o motivo da recusa.", exEmpty.getMessage());

        BusinessException exBlank = assertThrows(BusinessException.class,
                () -> useCase.execute(1L, tokenValido, "   "));
        assertEquals("Informe o motivo da recusa.", exBlank.getMessage());

        verifyNoInteractions(cadastroExternoGateway, processarRecusaTotemUseCase);
    }

    @Test
    @DisplayName("Deve lançar BusinessException sem consultar gateway quando motivo da recusa ultrapassar 500 caracteres")
    void deveLancarExcecaoQuandoMotivoMaiorQue500Caracteres() {
        Long tokenValido = System.currentTimeMillis() + 60_000L;
        String motivoLongo = "A".repeat(501);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(1L, tokenValido, motivoLongo));

        assertEquals("Motivo da recusa deve ter no máximo 500 caracteres.", ex.getMessage());
        verifyNoInteractions(cadastroExternoGateway, processarRecusaTotemUseCase);
    }

    @Test
    @DisplayName("Deve lançar BusinessException sem consultar gateway quando token estiver expirado")
    void deveLancarExcecaoQuandoTokenExpirado() {
        Long idCliente = 1L;
        Long tokenExpirado = System.currentTimeMillis() - 1_000L;

        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(idCliente, tokenExpirado, "Sem autorização"));

        assertEquals("Link expirado ou solicitação já decidida.", ex.getMessage());
        verifyNoInteractions(cadastroExternoGateway, processarRecusaTotemUseCase);
    }

    @Test
    @DisplayName("Deve lançar BusinessException sem consultar gateway quando token for nulo")
    void deveLancarExcecaoQuandoTokenNulo() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(1L, null, "Sem autorização"));

        assertEquals("Link expirado ou solicitação já decidida.", ex.getMessage());
        verifyNoInteractions(cadastroExternoGateway, processarRecusaTotemUseCase);
    }

    @Test
    @DisplayName("Deve lançar BusinessException sem consultar gateway quando cliente for nulo")
    void deveLancarExcecaoQuandoClienteNulo() {
        Long tokenValido = System.currentTimeMillis() + 60_000L;

        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(null, tokenValido, "Sem autorização"));

        assertEquals("Link expirado ou solicitação já decidida.", ex.getMessage());
        verifyNoInteractions(cadastroExternoGateway, processarRecusaTotemUseCase);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando solicitação não for encontrada para cliente e token")
    void deveLancarExcecaoQuandoSolicitacaoNaoEncontrada() {
        Long idCliente = 1L;
        Long tokenValido = System.currentTimeMillis() + 60_000L;

        when(cadastroExternoGateway.findTotemPendenteByClienteAndToken(idCliente, tokenValido))
                .thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(idCliente, tokenValido, "Sem autorização"));

        assertEquals("Link expirado ou solicitação já decidida.", ex.getMessage());
        verify(cadastroExternoGateway).findTotemPendenteByClienteAndToken(idCliente, tokenValido);
        verifyNoInteractions(processarRecusaTotemUseCase);
    }
}
