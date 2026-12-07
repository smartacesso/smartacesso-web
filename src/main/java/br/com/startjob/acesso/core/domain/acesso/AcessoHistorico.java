package br.com.startjob.acesso.core.domain.acesso;

import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.time.LocalDateTime;

/** Linha do histórico de acessos que a estação baixa ou mostra (findHistoryByClienteAndPeriod do legado). */
public record AcessoHistorico(Long id, LocalDateTime data, Long idPedestre, String uniqueIdPedestre, String nome,
                              String matricula, String empresa, TipoPedestre tipoPedestre, String tipo, String local,
                              String razao, String sentido, String equipamento, String cartao) {
}
