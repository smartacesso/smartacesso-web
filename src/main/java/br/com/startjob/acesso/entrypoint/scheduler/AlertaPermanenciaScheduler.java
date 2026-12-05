package br.com.startjob.acesso.entrypoint.scheduler;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.usecase.permanencia.AlertarPermanenciaUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Espelha o PermanenciaAlertaTask do legado (a cada minuto). Desligado por padrão: enquanto o legado
 * estiver no ar ele já roda essa rotina, e as duas juntas podem avisar a mesma entrada duas vezes.
 * Ligar com ALERTA_PERMANENCIA_ENABLED=true quando o legado sair.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class AlertaPermanenciaScheduler {

    private final AlertarPermanenciaUseCase useCase;
    private final SmartAcessoProperties properties;

    @Scheduled(initialDelayString = "${smartacesso.alerta-permanencia.fixed-delay-ms:60000}",
            fixedDelayString = "${smartacesso.alerta-permanencia.fixed-delay-ms:60000}")
    public void alertar() {
        if (!properties.getAlertaPermanencia().isEnabled()) {
            return;
        }
        try {
            int n = useCase.executar(LocalDateTime.now());
            if (n > 0) {
                log.info("Alerta de permanência: {} entrada(s) avisada(s)", n);
            }
        } catch (Exception e) {
            log.error("Erro na rotina de alerta de permanência", e);
        }
    }
}
