package br.com.startjob.acesso.core.domain.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.SerieAcessos.Agrupamento;

import java.util.List;
import java.util.Map;

/**
 * Liberações fora da regra no período: as manuais do operador (acesso sem pessoa e liberado) e os
 * pedidos de exceção decididos pelo gestor.
 *
 * @param liberados todas as liberações do período, para a parte que foi manual
 * @param pontos manuais por hora (até um dia) ou por dia, na coluna liberados
 * @param pedidos os mais recentes, até {@code limitePedidos}
 * @param nomesEstacao nome de cada estação pelo id, do último batimento
 * @param minutosMedioDecisao média entre pedido e decisão; null sem pedido decidido
 */
public record RelatorioLiberacoes(
        Agrupamento agrupamento,
        long manuais,
        long manuaisPeriodoAnterior,
        long liberados,
        List<Contagem> pontos,
        List<Contagem> motivos,
        List<Contagem> porEquipamento,
        long pedidosTotal,
        long aprovados,
        long recusados,
        long pendentes,
        Long minutosMedioDecisao,
        List<PedidoExcecao> pedidos,
        int limitePedidos,
        Map<Long, String> nomesEstacao
) {
}
