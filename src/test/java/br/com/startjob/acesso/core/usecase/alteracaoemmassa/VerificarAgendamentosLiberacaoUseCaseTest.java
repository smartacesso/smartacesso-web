package br.com.startjob.acesso.core.usecase.alteracaoemmassa;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.AgendamentoLiberacaoPendente;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.ResultadoVerificacaoAgendamentos;
import br.com.startjob.acesso.core.gateway.AlteracaoEmMassaGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VerificarAgendamentosLiberacaoUseCaseTest {

    @Mock
    private AlteracaoEmMassaGateway alteracaoEmMassaGateway;
    @Mock
    private DesktopSyncGateway desktopSyncGateway;

    @InjectMocks
    private VerificarAgendamentosLiberacaoUseCase useCase;

    @Test
    @DisplayName("Deve ativar agendamentos no período, ignorar já ativados, expirar vencidos em lote e notificar clientes")
    void deveAtivarEExpirarAgendamentos() {
        LocalDateTime agora = LocalDateTime.of(2026, 12, 4, 15, 0, 0);

        AgendamentoLiberacaoPendente paraAtivar = new AgendamentoLiberacaoPendente(
                10L, 1L,
                LocalDateTime.of(2026, 12, 4, 14, 0, 0),
                LocalDateTime.of(2026, 12, 4, 16, 0, 0),
                false, "Reunião"
        );
        AgendamentoLiberacaoPendente jaAtivado = new AgendamentoLiberacaoPendente(
                20L, 1L,
                LocalDateTime.of(2026, 12, 4, 14, 0, 0),
                LocalDateTime.of(2026, 12, 4, 16, 0, 0),
                true, "Já ativo"
        );
        AgendamentoLiberacaoPendente expirado1 = new AgendamentoLiberacaoPendente(
                30L, 1L,
                LocalDateTime.of(2026, 12, 4, 8, 0, 0),
                LocalDateTime.of(2026, 12, 4, 12, 0, 0),
                true, "Manhã"
        );
        AgendamentoLiberacaoPendente expirado2 = new AgendamentoLiberacaoPendente(
                40L, 2L,
                LocalDateTime.of(2026, 12, 4, 8, 0, 0),
                LocalDateTime.of(2026, 12, 4, 12, 0, 0),
                true, "Manhã"
        );

        when(alteracaoEmMassaGateway.buscarAgendamentosProntosAfterId(0L, agora, 200))
                .thenReturn(List.of(paraAtivar, jaAtivado, expirado1, expirado2));
        when(alteracaoEmMassaGateway.buscarAgendamentosProntosAfterId(40L, agora, 200))
                .thenReturn(List.of());

        when(alteracaoEmMassaGateway.ativarAgendamento(eq(10L), contains("JUSTIFICATIVA: Reunião"), eq(agora)))
                .thenReturn(1);
        when(alteracaoEmMassaGateway.expirarAgendamentosEmLote(
                eq(List.of(30L, 40L)), eq("Atualizado : 04/12/2026 15:00:00"), eq(agora)
        )).thenReturn(2);

        ResultadoVerificacaoAgendamentos resultado = useCase.execute(agora);

        assertEquals(1, resultado.ativados());
        assertEquals(2, resultado.expirados());
        assertEquals(Set.of(1L, 2L), resultado.clientesNotificados());

        verify(alteracaoEmMassaGateway, never()).ativarAgendamento(eq(20L), anyString(), any());
        verify(desktopSyncGateway, times(1)).notificarSyncImediato(1L);
        verify(desktopSyncGateway, times(1)).notificarSyncImediato(2L);
    }
}
