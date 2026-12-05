package br.com.startjob.acesso.core.domain.relatorio;

import br.com.startjob.acesso.core.enumeration.TipoPedestre;

/**
 * Quem mais foi negado no período. Sem pessoa cadastrada (cartão ou digital desconhecidos), a linha é
 * do cartão recebido.
 */
public record NegacaoPessoa(
        Long idPedestre,
        String nome,
        TipoPedestre tipo,
        String matricula,
        String empresa,
        String cartao,
        long total,
        String motivoPrincipal
) {
}
