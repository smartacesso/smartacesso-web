package br.com.startjob.acesso.core.usecase.estacao;

import br.com.startjob.acesso.core.domain.estacao.AvaliacaoSaude;
import br.com.startjob.acesso.core.domain.estacao.BatimentoEstacao;
import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao;
import br.com.startjob.acesso.core.gateway.AlertaPermanenciaGateway;
import br.com.startjob.acesso.core.gateway.EstacaoSaudeGateway;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Batimento da estação (POST /access/heartbeat, PortariaOperacaoService.registrarHeartbeat do legado).
 * O desvio de relógio é o relógio da estação menos o do servidor, em segundos. A avaliação é a mesma da
 * tela de saúde ({@link AvaliacaoSaude}); quando a estação passa a crítica, os gerenciais do app do cliente
 * recebem um push, uma vez até ela voltar ao normal.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RegistrarBatimentoEstacaoUseCase {

    private final EstacaoSaudeGateway gateway;
    private final AlertaPermanenciaGateway destinatarios;
    private final AppPushNotificationUseCase push;
    private final Clock clock = Clock.systemDefaultZone();

    /** Dados do batimento como a estação manda; {@code relogioEpoch} é o relógio dela. */
    public record Batimento(String nome, Boolean coreOnline, Boolean topdataOnline, String catracas,
                            Long syncPedestreEpoch, Long syncLogEpoch, Integer syncIntervaloMin,
                            Long ultimoEventoHikEpoch, Integer qtdNaoGirou, String versaoCore, Long relogioEpoch,
                            Long pendCadastros, Long pendAcessos, Long pendConsumoCredito, Long semUniqueId,
                            Boolean tempoRealConectado) {
    }

    public SaudeEstacao registrar(Long idCliente, Long idEstacao, Batimento d) {
        long agoraMs = clock.millis();
        LocalDateTime agora = LocalDateTime.now(clock);
        Long desvio = d.relogioEpoch() == null ? null : (d.relogioEpoch() - agoraMs) / 1000L;
        BatimentoEstacao b = new BatimentoEstacao(idEstacao, d.nome(), agora, d.coreOnline(), d.topdataOnline(),
                d.catracas(), d.syncPedestreEpoch(), d.syncLogEpoch(), d.syncIntervaloMin(),
                d.ultimoEventoHikEpoch(), d.qtdNaoGirou(), d.versaoCore(), desvio, d.pendCadastros(),
                d.pendAcessos(), d.pendConsumoCredito(), d.semUniqueId(), d.tempoRealConectado());
        SaudeEstacao saude = AvaliacaoSaude.avaliar(b, agora, ZoneId.systemDefault());
        boolean critico = !saude.motivos().isEmpty();
        if (gateway.gravar(idCliente, b, critico, String.join("; ", saude.motivos()))) {
            alertar(idCliente, d.nome());
        }
        return saude;
    }

    private void alertar(Long idCliente, String nomeEstacao) {
        try {
            String titulo = "Estação crítica";
            String corpo = (nomeEstacao != null ? nomeEstacao : "Estação") + " precisa de atenção";
            push.enviarParaPedestres(destinatarios.gerenciaisDoCliente(idCliente), titulo, corpo,
                    AppPushNotificationUseCase.montarPayload("saude", "/perfil", null, titulo, corpo));
        } catch (RuntimeException e) {
            log.warn("Falha ao enviar push de saúde da estação cliente={}", idCliente, e);
        }
    }
}
