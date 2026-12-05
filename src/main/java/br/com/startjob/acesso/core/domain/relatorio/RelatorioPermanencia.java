package br.com.startjob.acesso.core.domain.relatorio;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

/**
 * Tempo dentro no mês por pessoa, com a cota mensal (TB_COTAS) e o saldo.
 *
 * @param ate até quando a entrada sem saída foi contada (fim do mês ou agora)
 */
public record RelatorioPermanencia(YearMonth mes, LocalDateTime ate, List<Pessoa> pessoas, long totalMinutos) {

    /**
     * @param cotaMinutos nula quando a pessoa não tem cota no mês
     * @param saldoMinutos cota menos o tempo; negativo passou da cota
     */
    public record Pessoa(Long idPedestre, String nome, String matricula, String empresa, long minutos,
                         Long cotaMinutos, Long saldoMinutos, int semSaida) {
    }
}
