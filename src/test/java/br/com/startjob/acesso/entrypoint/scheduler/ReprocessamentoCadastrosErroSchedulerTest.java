package br.com.startjob.acesso.entrypoint.scheduler;

import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.usecase.cadastroerro.CadastrosComErroUseCase;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ReprocessamentoCadastrosErroSchedulerTest {

    private final CadastroExternoGateway cadastros = mock(CadastroExternoGateway.class);
    private final CadastrosComErroUseCase useCase = mock(CadastrosComErroUseCase.class);
    private final DesktopSyncGateway desktop = mock(DesktopSyncGateway.class);

    @Test
    void desligadoNaoFazNada() {
        new ReprocessamentoCadastrosErroScheduler(cadastros, useCase, desktop, false).executar();
        verifyNoInteractions(cadastros, useCase, desktop);
    }

    @Test
    void soTentaClientesConectadosEUmaFalhaNaoParaOsOutros() {
        when(cadastros.findClientesComErrosInternos()).thenReturn(List.of(1L, 2L, 3L));
        when(desktop.isClienteConectado(1L)).thenReturn(true);
        when(desktop.isClienteConectado(2L)).thenReturn(false);
        when(desktop.isClienteConectado(3L)).thenReturn(true);
        doThrow(new RuntimeException("x")).when(useCase).reprocessarNoCliente(1L);

        int tentados = new ReprocessamentoCadastrosErroScheduler(cadastros, useCase, desktop, true).reprocessar();

        assertThat(tentados).isEqualTo(2);
        verify(useCase).reprocessarNoCliente(3L);
        verify(useCase, never()).reprocessarNoCliente(2L);
    }

    @Test
    void falhaAoListarNaoDerrubaARotina() {
        when(cadastros.findClientesComErrosInternos()).thenThrow(new RuntimeException("banco fora"));
        assertThat(new ReprocessamentoCadastrosErroScheduler(cadastros, useCase, desktop, true).reprocessar())
                .isZero();
        verify(useCase, never()).reprocessarNoCliente(anyLong());
    }
}
