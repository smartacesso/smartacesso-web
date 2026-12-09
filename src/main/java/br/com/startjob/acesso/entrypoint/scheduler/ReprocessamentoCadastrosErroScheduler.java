package br.com.startjob.acesso.entrypoint.scheduler;

import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.usecase.cadastroerro.CadastrosComErroUseCase;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reenvia a cada 5 minutos os cadastros que falharam ao ir para a estação (CadastroErroService/timer do legado:
 * 90 s depois de subir, todos os clientes, uma execução por vez). Só tenta clientes com estação conectada.
 *
 * <p>Desligado por padrão: com o legado no ar, os dois reenviariam o mesmo cadastro. Ligar com
 * REPROCESSAR_CADASTROS_ERRO_ENABLED=true quando o legado sair.
 */
@Slf4j
@Component
public class ReprocessamentoCadastrosErroScheduler {

    private final CadastroExternoGateway cadastros;
    private final CadastrosComErroUseCase cadastrosComErro;
    private final DesktopSyncGateway desktop;
    private final boolean ligado;
    private final AtomicBoolean rodando = new AtomicBoolean(false);

    public ReprocessamentoCadastrosErroScheduler(
            CadastroExternoGateway cadastros,
            CadastrosComErroUseCase cadastrosComErro,
            DesktopSyncGateway desktop,
            @Value("${smartacesso.cadastros-erro.reprocessar-automatico:false}") boolean ligado) {
        this.cadastros = cadastros;
        this.cadastrosComErro = cadastrosComErro;
        this.desktop = desktop;
        this.ligado = ligado;
    }

    @Scheduled(initialDelay = 90_000L, fixedDelay = 300_000L)
    public void executar() {
        if (ligado) {
            reprocessar();
        }
    }

    /** @return quantos clientes foram tentados */
    int reprocessar() {
        if (!rodando.compareAndSet(false, true)) {
            return 0;
        }
        try {
            List<Long> clientes = cadastros.findClientesComErrosInternos();
            int tentados = 0;
            for (Long cliente : clientes) {
                if (cliente == null || !desktop.isClienteConectado(cliente)) {
                    continue;
                }
                tentados++;
                try {
                    cadastrosComErro.reprocessarNoCliente(cliente);
                } catch (RuntimeException e) {
                    log.warn("Reprocessamento automático falhou no cliente {}: {}", cliente, e.getMessage());
                }
            }
            return tentados;
        } catch (RuntimeException e) {
            log.warn("Reprocessamento automático de cadastros com erro não rodou: {}", e.getMessage());
            return 0;
        } finally {
            rodando.set(false);
        }
    }
}
