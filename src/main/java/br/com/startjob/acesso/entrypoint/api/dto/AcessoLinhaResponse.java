package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.time.LocalDateTime;

/**
 * Uma linha do relatório de acessos.
 *
 * @param origem  PEDESTRE, VISITANTE ou LIBERACAO_MANUAL (acesso sem pessoa)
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
        OrigemAcesso origem = l.idPedestre() == null
                ? OrigemAcesso.LIBERACAO_MANUAL
                : TipoPedestre.VISITANTE.equals(l.tipoPedestre()) ? OrigemAcesso.VISITANTE : OrigemAcesso.PEDESTRE;
        return new AcessoLinhaResponse(l.id(), l.data(), l.idPedestre(), l.nome(), origem, l.matricula(),
                l.empresa(), l.equipamento(), l.local(), l.sentido(), l.tipo(), l.razao(), l.cartao());
    }
}
