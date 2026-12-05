package br.com.startjob.acesso.core.usecase.alteracaoemmassa;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.AgendamentoLiberacaoPendente;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.ResultadoVerificacaoAgendamentos;
import br.com.startjob.acesso.core.gateway.AlteracaoEmMassaGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Rotina periódica de verificação de agendamentos de liberação de pedestres.
 * <p>
 * Espelha {@code AgendamentoLiberacaoTask} + {@code PedestreEJB.verificarAgendamentos()} do legado:
 * <ul>
 *     <li>Ativa liberação ({@code sempreLiberado=true}, {@code agendamentoLiberado=true}) quando o período inicia.</li>
 *     <li>Expira liberação ({@code sempreLiberado=false}, limpa datas e justificativa) quando o período termina.</li>
 * </ul>
 * Otimizações sobre o legado: consulta leve por projeção (sem carregar fotos/coleções), filtragem
 * prévia por {@code dataInicio <= agora}, expiração em lote e notificação imediata aos desktops
 * dos clientes afetados.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class VerificarAgendamentosLiberacaoUseCase {

    static final int TAMANHO_LOTE = 200;

    private final AlteracaoEmMassaGateway alteracaoEmMassaGateway;
    private final DesktopSyncGateway desktopSyncGateway;

    @Transactional
    public ResultadoVerificacaoAgendamentos execute() {
        return execute(LocalDateTime.now());
    }

    @Transactional
    public ResultadoVerificacaoAgendamentos execute(LocalDateTime agora) {
        LocalDateTime referenciaAgora = agora != null ? agora : LocalDateTime.now();
        Long lastId = 0L;
        int ativados = 0;
        int expirados = 0;
        Set<Long> clientesAfetados = new LinkedHashSet<>();
        String observacoesExpirado = AlteracaoEmMassaHelper.montaObservacoesAgendamentoExpirado(referenciaAgora);

        while (true) {
            List<AgendamentoLiberacaoPendente> lote = alteracaoEmMassaGateway
                    .buscarAgendamentosProntosAfterId(lastId, referenciaAgora, TAMANHO_LOTE);
            if (lote == null || lote.isEmpty()) {
                break;
            }

            List<Long> idsParaExpirar = new ArrayList<>();

            for (AgendamentoLiberacaoPendente item : lote) {
                if (item == null || item.idPedestre() == null) {
                    continue;
                }
                lastId = item.idPedestre();

                LocalDateTime inicio = item.dataInicioPeriodoAgendamento();
                LocalDateTime fim = item.dataFimPeriodoAgendamento();
                if (inicio == null || fim == null || referenciaAgora.isBefore(inicio)) {
                    continue;
                }

                if (referenciaAgora.isAfter(fim)) {
                    idsParaExpirar.add(item.idPedestre());
                    if (item.idCliente() != null) {
                        clientesAfetados.add(item.idCliente());
                    }
                    continue;
                }

                // Dentro do período: ativa caso ainda não tenha sido liberado pelo agendamento
                if (!Boolean.TRUE.equals(item.agendamentoLiberado())) {
                    String observacoesAtivo = AlteracaoEmMassaHelper.montaObservacoesAgendamentoAtivo(
                            inicio, fim, item.justificativa());
                    int atualizados = alteracaoEmMassaGateway.ativarAgendamento(
                            item.idPedestre(), observacoesAtivo, referenciaAgora);
                    if (atualizados > 0) {
                        ativados += atualizados;
                        if (item.idCliente() != null) {
                            clientesAfetados.add(item.idCliente());
                        }
                    }
                }
            }

            if (!idsParaExpirar.isEmpty()) {
                expirados += alteracaoEmMassaGateway.expirarAgendamentosEmLote(
                        idsParaExpirar, observacoesExpirado, referenciaAgora);
            }
        }

        for (Long idCliente : clientesAfetados) {
            desktopSyncGateway.notificarSyncImediato(idCliente);
        }

        if (ativados > 0 || expirados > 0) {
            log.info("Verificação de agendamentos de liberação concluída: ativados={}, expirados={}, clientesNotificados={}",
                    ativados, expirados, clientesAfetados.size());
        }

        return new ResultadoVerificacaoAgendamentos(ativados, expirados, clientesAfetados);
    }
}
