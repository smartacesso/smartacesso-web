package br.com.startjob.acesso.entrypoint.scheduler;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.domain.rhid.ConfigRhid;
import br.com.startjob.acesso.core.domain.rhid.ResultadoAfdRhid;
import br.com.startjob.acesso.core.domain.rhid.ResultadoExportacaoRhid;
import br.com.startjob.acesso.core.domain.rhid.RhidRegras;
import br.com.startjob.acesso.core.gateway.ConfiguracaoRhidGateway;
import br.com.startjob.acesso.core.usecase.rhid.ExportarAfdRhidUseCase;
import br.com.startjob.acesso.core.usecase.rhid.ExportarRhidUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rotinas RHID do RhidAgendadorService do legado, conferidas a cada minuto: exportação de funcionários por
 * intervalo (mínimo 15 min; a primeira um minuto depois de subir) ou nas horas configuradas, e o AFD nas horas
 * configuradas. Só roda para quem já fez a importação completa.
 *
 * <p>Desligado por padrão: enquanto o legado estiver no ar ele já roda essas rotinas, e as duas juntas mandariam
 * tudo em dobro ao RHID. Ligar com RHID_ROTINAS_ENABLED=true quando o legado sair.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class RhidScheduler {

    private final ConfiguracaoRhidGateway configs;
    private final ExportarRhidUseCase exportar;
    private final ExportarAfdRhidUseCase afd;
    private final SmartAcessoProperties properties;

    /** Última execução por rotina (ex.: "exp-3", "exp-3-22", "afd-3-22"). */
    private final Map<String, LocalDateTime> ultima = new ConcurrentHashMap<>();
    private final LocalDateTime inicio = LocalDateTime.now();

    @Scheduled(initialDelay = 60_000L, fixedDelay = 60_000L)
    public void executar() {
        if (!properties.getRhid().isEnabled()) {
            return;
        }
        executarEm(LocalDateTime.now());
    }

    void executarEm(LocalDateTime agora) {
        List<ConfigRhid> todas;
        try {
            todas = configs.todas();
        } catch (RuntimeException e) {
            log.warn("Rotinas RHID: não foi possível ler as configurações: {}", e.getMessage());
            return;
        }
        for (ConfigRhid c : todas) {
            if (Boolean.TRUE.equals(c.getExportacaoAutomatica()) && c.getUltimaExportacao() != null
                    && exportacaoVence(c, agora)) {
                rodarExportacao(c);
            }
            if (Boolean.TRUE.equals(c.getAfdExportacaoAutomatica()) && afdVence(c, agora)) {
                rodarAfd(c);
            }
        }
    }

    boolean exportacaoVence(ConfigRhid c, LocalDateTime agora) {
        Integer intervalo = c.getIntervaloMinutos();
        if (intervalo != null && intervalo >= ConfigRhid.INTERVALO_MINUTOS_MINIMO) {
            String chave = "exp-" + c.getId();
            LocalDateTime ant = ultima.get(chave);
            boolean vence = ant == null ? !agora.isBefore(inicio.plusMinutes(1))
                    : !agora.isBefore(ant.plusMinutes(intervalo));
            if (vence) {
                ultima.put(chave, agora);
            }
            return vence;
        }
        return naHora(RhidRegras.resolverHoras(c.getHorasExecucaoAutomatica(), c.getHoraExecucaoAutomatica(),
                ConfigRhid.HORA_EXECUCAO_PADRAO), "exp-" + c.getId(), agora);
    }

    boolean afdVence(ConfigRhid c, LocalDateTime agora) {
        return naHora(RhidRegras.parseHoras(c.getAfdHorasExecucao()), "afd-" + c.getId(), agora);
    }

    /** Uma vez por hora configurada por dia. */
    private boolean naHora(List<Integer> horas, String prefixo, LocalDateTime agora) {
        if (!horas.contains(agora.getHour())) {
            return false;
        }
        String chave = prefixo + "-" + agora.getHour();
        LocalDateTime ant = ultima.get(chave);
        if (ant != null && ant.toLocalDate().equals(agora.toLocalDate())) {
            return false;
        }
        ultima.put(chave, agora);
        return true;
    }

    private void rodarExportacao(ConfigRhid c) {
        try {
            ResultadoExportacaoRhid r = exportar.automatica(c.getId());
            log.info("Exportação RHID automática config={}: processados={} criados={} atualizados={} erros={} avisos={}",
                    c.getId(), r.getTotalProcessados(), r.getTotalCriados(), r.getTotalAtualizados(), r.getTotalErros(),
                    r.getTotalAvisos());
        } catch (RuntimeException e) {
            log.error("Erro na exportação automática RHID config={}: {}", c.getId(), e.getMessage(), e);
        }
    }

    private void rodarAfd(ConfigRhid c) {
        try {
            ResultadoAfdRhid r = afd.automatica(c.getId());
            log.info("AFD RHID automático config={}: arquivos={} erros={}", c.getId(), r.getTotalArquivos(),
                    r.getTotalErros());
        } catch (RuntimeException e) {
            log.error("Erro na exportação automática de AFD config={}: {}", c.getId(), e.getMessage(), e);
        }
    }
}
