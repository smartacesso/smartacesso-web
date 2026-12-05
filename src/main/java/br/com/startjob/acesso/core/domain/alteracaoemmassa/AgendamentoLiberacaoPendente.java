package br.com.startjob.acesso.core.domain.alteracaoemmassa;

import java.time.LocalDateTime;

public record AgendamentoLiberacaoPendente(
        Long idPedestre,
        Long idCliente,
        LocalDateTime dataInicioPeriodoAgendamento,
        LocalDateTime dataFimPeriodoAgendamento,
        Boolean agendamentoLiberado,
        String justificativa
) {
}
