package br.com.startjob.acesso.core.domain.relatorio;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Quantas pessoas estavam dentro em cada hora do dia.
 *
 * @param pico              maior número de pessoas dentro ao mesmo tempo no dia
 * @param horarioPico       primeira vez que o pico foi atingido
 * @param pessoas           pessoas diferentes que entraram no dia
 * @param permanenciaMedia  minutos entre entrada e saída, para as saídas do dia; null sem saídas
 * @param dentroNoFim       dentro no fim do dia, ou agora quando o dia é hoje
 */
public record OcupacaoDia(
        LocalDate data,
        int semanasComparadas,
        List<HoraOcupacao> horas,
        int pico,
        LocalDateTime horarioPico,
        double mediaPicoSemanas,
        long pessoas,
        long entradas,
        long saidas,
        Long permanenciaMedia,
        int dentroNoFim
) {
    /**
     * @param presentes     máximo de pessoas dentro durante a hora; null para hora que ainda não chegou
     * @param mediaSemanas  média do mesmo máximo nas semanas anteriores
     */
    public record HoraOcupacao(int hora, long entradas, long saidas, Integer presentes, double mediaSemanas) {
    }
}
