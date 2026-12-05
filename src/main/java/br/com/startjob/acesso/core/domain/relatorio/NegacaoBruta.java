package br.com.startjob.acesso.core.domain.relatorio;

import br.com.startjob.acesso.core.enumeration.TipoPedestre;

/** Linha de GROUP BY de negações por pessoa (ou cartão, sem pessoa) e motivo. */
public record NegacaoBruta(
        Long idPedestre,
        String nome,
        TipoPedestre tipo,
        String matricula,
        String empresa,
        String cartao,
        String razao,
        long quantidade
) {
}
