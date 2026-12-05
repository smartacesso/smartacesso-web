package br.com.startjob.acesso.core.domain.relatorio;

import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.time.LocalDateTime;

/**
 * Pedido de exceção da portaria (TB_SOLICITACAO_LIBERACAO).
 *
 * @param status PENDENTE, APROVADA ou RECUSADA
 * @param aprovador quem decidiu, pelo aplicativo
 */
public record PedidoExcecao(
        Long id,
        LocalDateTime dataPedido,
        Long idPedestre,
        String nome,
        TipoPedestre tipo,
        String matricula,
        String cartao,
        String equipamento,
        Long idEstacao,
        String motivo,
        String status,
        String aprovador,
        String motivoDecisao,
        LocalDateTime dataDecisao
) {
}
