package br.com.startjob.acesso.entrypoint.scheduler;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.usecase.alteracaoemmassa.VerificarAgendamentosLiberacaoUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Rotina agendada que espelha {@code AgendamentoLiberacaoTask} do legado,
 * executando periodicamente a ativação e expiração dos períodos de liberação agendados.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class AgendamentoLiberacaoScheduler {

    private final VerificarAgendamentosLiberacaoUseCase verificarAgendamentosLiberacaoUseCase;
    private final SmartAcessoProperties properties;

    @Scheduled(fixedDelayString = "${smartacesso.agendamento-liberacao.fixed-delay-ms:60000}")
    public void verificarAgendamentos() {
        if (properties.getAgendamentoLiberacao() != null
                && !properties.getAgendamentoLiberacao().isEnabled()) {
            return;
        }
        try {
            verificarAgendamentosLiberacaoUseCase.execute();
        } catch (Exception e) {
            log.error("Erro ao executar rotina de verificação de agendamentos de liberação", e);
        }
    }
}
