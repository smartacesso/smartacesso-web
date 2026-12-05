package br.com.startjob.acesso.core.domain.relatorio;

import java.time.LocalDate;
import java.util.List;

/**
 * Refeições do período para uma empresa: entradas liberadas classificadas pela faixa de horário.
 *
 * @param tabela "ALVO", "RONA" ou nulo quando a empresa não tem faixas
 * @param porRefeicao na ordem das faixas, com zeros
 * @param porDia total de refeições (sem "fora do horário") de cada dia do período
 */
public record RelatorioRefeicoes(String empresa, String tabela, List<Item> porRefeicao, long total, long foraDoHorario,
                                 List<Dia> porDia) {

    public record Item(String refeicao, long quantidade) {
    }

    public record Dia(LocalDate data, long quantidade) {
    }
}
