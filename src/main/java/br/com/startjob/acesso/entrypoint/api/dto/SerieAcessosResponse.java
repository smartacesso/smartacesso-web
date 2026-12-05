package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.relatorio.SerieAcessos;

import java.util.List;

/**
 * Totais do relatório de acessos. {@code agrupamento} diz se os pontos são horas ("0".."23") ou dias
 * ("2026-12-04"). {@code totalPeriodoAnterior} é o total do período de mesmo tamanho logo antes.
 */
public record SerieAcessosResponse(
        String agrupamento,
        long total,
        long liberados,
        long negados,
        long naoGirou,
        long pessoas,
        List<ContagemResponse> pontos,
        List<ContagemResponse> porEquipamento,
        Long totalPeriodoAnterior
) {
    public static SerieAcessosResponse from(SerieAcessos s) {
        return new SerieAcessosResponse(s.agrupamento().name(), s.total(), s.liberados(), s.negados(),
                s.naoGirou(), s.pessoas(),
                s.pontos().stream().map(ContagemResponse::from).toList(),
                s.porEquipamento().stream().map(ContagemResponse::from).toList(),
                s.totalPeriodoAnterior());
    }
}
