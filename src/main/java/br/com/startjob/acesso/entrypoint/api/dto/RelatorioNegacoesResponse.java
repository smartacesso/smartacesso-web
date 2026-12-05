package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.relatorio.NegacaoPessoa;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioNegacoes;

import java.util.List;

/**
 * @param agrupamento HORA (período de até um dia) ou DIA
 * @param tentativas tudo que chegou à catraca no filtro: liberados, negados e não girou
 */
public record RelatorioNegacoesResponse(
        String agrupamento,
        long negados,
        long tentativas,
        long pessoas,
        long negadosPeriodoAnterior,
        List<ContagemResponse> pontos,
        List<ContagemResponse> motivos,
        List<ContagemResponse> porEquipamento,
        List<PessoaResponse> porPessoa
) {
    /** @param cartao só quando não há pessoa cadastrada (cartão ou digital desconhecidos) */
    public record PessoaResponse(Long idPedestre, String nome, String tipo, String matricula, String empresa,
                                 String cartao, long total, String motivoPrincipal) {
        static PessoaResponse from(NegacaoPessoa p) {
            return new PessoaResponse(p.idPedestre(), p.nome(), p.tipo() == null ? null : p.tipo().name(),
                    p.matricula(), p.empresa(), p.cartao(), p.total(), p.motivoPrincipal());
        }
    }

    public static RelatorioNegacoesResponse from(RelatorioNegacoes r) {
        return new RelatorioNegacoesResponse(r.agrupamento().name(), r.negados(), r.tentativas(), r.pessoas(),
                r.negadosPeriodoAnterior(),
                r.pontos().stream().map(ContagemResponse::from).toList(),
                r.motivos().stream().map(ContagemResponse::from).toList(),
                r.porEquipamento().stream().map(ContagemResponse::from).toList(),
                r.porPessoa().stream().map(PessoaResponse::from).toList());
    }
}
