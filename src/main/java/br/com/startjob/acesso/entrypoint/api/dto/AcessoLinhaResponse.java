package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.time.LocalDateTime;

/**
 * Uma linha do relatório de acessos.
 *
 * @param origem  PEDESTRE, VISITANTE ou LIBERACAO_MANUAL (sem pessoa e liberado) ou NAO_IDENTIFICADO (sem pessoa e negado)
 * @param tipo    ATIVO (liberado), INATIVO (negado) ou INDEFINIDO (não girou), como gravado pela estação
 */
public record AcessoLinhaResponse(
        Long id,
        LocalDateTime data,
        Long idPedestre,
        String nome,
        OrigemAcesso origem,
        String matricula,
        String empresa,
        String equipamento,
        String local,
        String sentido,
        String tipo,
        String razao,
        String cartao
) {
    public static AcessoLinhaResponse from(LinhaAcesso l) {
        OrigemAcesso origem = OrigemAcesso.de(l.idPedestre(),
                TipoPedestre.VISITANTE.equals(l.tipoPedestre()), l.tipo());
        return new AcessoLinhaResponse(l.id(), l.data(), l.idPedestre(), l.nome(), origem, l.matricula(),
                l.empresa(), l.equipamento(), l.local(), l.sentido(), l.tipo(), l.razao(), l.cartao());
    }
}
