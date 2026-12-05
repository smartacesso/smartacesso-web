package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.relatorio.OcupacaoDia;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * @param permanenciaMedia minutos; null quando ninguém saiu no dia
 */
public record OcupacaoResponse(
        LocalDate data,
        int semanasComparadas,
        List<HoraResponse> horas,
        int pico,
        LocalDateTime horarioPico,
        double mediaPicoSemanas,
        long pessoas,
        long entradas,
        long saidas,
        Long permanenciaMedia,
        int dentroNoFim
) {
    /** @param presentes máximo de pessoas dentro na hora; null para hora que ainda não chegou */
    public record HoraResponse(int hora, long entradas, long saidas, Integer presentes, double mediaSemanas) {
    }

    public static OcupacaoResponse from(OcupacaoDia o) {
        return new OcupacaoResponse(o.data(), o.semanasComparadas(),
                o.horas().stream()
                        .map(h -> new HoraResponse(h.hora(), h.entradas(), h.saidas(), h.presentes(), h.mediaSemanas()))
                        .toList(),
                o.pico(), o.horarioPico(), o.mediaPicoSemanas(), o.pessoas(), o.entradas(), o.saidas(),
                o.permanenciaMedia(), o.dentroNoFim());
    }
}
