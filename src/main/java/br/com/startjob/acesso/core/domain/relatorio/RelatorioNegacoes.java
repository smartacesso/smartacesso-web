package br.com.startjob.acesso.core.domain.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.SerieAcessos.Agrupamento;

import java.util.List;

/**
 * Negações do período: quantas, de quantas tentativas, por quê, onde e com quem.
 *
 * @param tentativas liberados, negados e não girou: tudo que chegou à catraca
 * @param pontos por hora (até um dia) ou por dia, com liberados e negados, para a taxa
 */
public record RelatorioNegacoes(
        Agrupamento agrupamento,
        long negados,
        long tentativas,
        long pessoas,
        long negadosPeriodoAnterior,
        List<Contagem> pontos,
        List<Contagem> motivos,
        List<Contagem> porEquipamento,
        List<NegacaoPessoa> porPessoa
) {
}
