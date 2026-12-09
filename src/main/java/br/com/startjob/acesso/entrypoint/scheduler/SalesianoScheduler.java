package br.com.startjob.acesso.entrypoint.scheduler;

import br.com.startjob.acesso.core.usecase.salesiano.ImportarSalesianoUseCase;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Importação Salesiano a cada 3 minutos (registraTimerSalesiano do legado). Desligada por padrão; ligar com
 * SALESIANO_ENABLED=true e SALESIANO_TOTVS_URL/USUARIO/SENHA no servidor da marca Salesianos.
 */
@Slf4j
@Component
public class SalesianoScheduler {

    private final ImportarSalesianoUseCase importar;
    private final boolean ligado;

    public SalesianoScheduler(ImportarSalesianoUseCase importar,
                              @Value("${smartacesso.salesiano.enabled:false}") boolean ligado) {
        this.importar = importar;
        this.ligado = ligado;
    }

    @Scheduled(initialDelay = 60_000L, fixedDelay = 180_000L)
    public void executar() {
        if (!ligado) {
            return;
        }
        if (!importar.configurado()) {
            log.warn("Integração Salesiano ligada sem SALESIANO_TOTVS_URL/USUARIO/SENHA; nada a fazer.");
            return;
        }
        try {
            importar.importar();
        } catch (RuntimeException e) {
            log.warn("Integração Salesiano falhou: {}", e.getMessage());
        }
    }
}
