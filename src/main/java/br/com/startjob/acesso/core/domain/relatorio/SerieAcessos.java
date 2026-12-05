package br.com.startjob.acesso.core.domain.relatorio;

import java.util.List;

/**
 * Totais do relatório de acessos para o gráfico. Período de até um dia vem por hora; mais longo, por dia.
 */
public record SerieAcessos(
        Agrupamento agrupamento,
        long total,
        long liberados,
        long negados,
        long naoGirou,
        long pessoas,
        List<Contagem> pontos,
        List<Contagem> porEquipamento,
        Long totalPeriodoAnterior
) {
    public enum Agrupamento { HORA, DIA }
}
