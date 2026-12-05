package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.relatorio.ResumoPainel;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record PainelResponse(
        LocalDate data,
        int semanasComparadas,
        IndicadorResponse acessos,
        IndicadorResponse liberados,
        IndicadorResponse negados,
        IndicadorResponse naoGirou,
        IndicadorResponse pessoas,
        IndicadorResponse visitantes,
        IndicadorResponse liberacoesManuais,
        Long dentroAgora,
        List<HoraResponse> porHora,
        List<ContagemResponse> porEquipamento,
        List<ContagemResponse> motivosNegacao,
        List<AcessoLinhaResponse> ultimos,
        LocalDateTime ultimoRegistroRecebido
) {
    public record IndicadorResponse(long valor, double media) {
        static IndicadorResponse from(ResumoPainel.Indicador i) {
            return new IndicadorResponse(i.valor(), i.media());
        }
    }

    public record HoraResponse(int hora, long liberados, long negados, double mediaSemanas) {
    }

    public static PainelResponse from(ResumoPainel r) {
        return new PainelResponse(
                r.data(),
                r.semanasComparadas(),
                IndicadorResponse.from(r.acessos()),
                IndicadorResponse.from(r.liberados()),
                IndicadorResponse.from(r.negados()),
                IndicadorResponse.from(r.naoGirou()),
                IndicadorResponse.from(r.pessoas()),
                IndicadorResponse.from(r.visitantes()),
                IndicadorResponse.from(r.liberacoesManuais()),
                r.dentroAgora(),
                r.porHora().stream()
                        .map(h -> new HoraResponse(h.hora(), h.liberados(), h.negados(), h.mediaSemanas()))
                        .toList(),
                r.porEquipamento().stream().map(ContagemResponse::from).toList(),
                r.motivosNegacao().stream().map(ContagemResponse::from).toList(),
                r.ultimos().stream().map(AcessoLinhaResponse::from).toList(),
                r.ultimoRegistroRecebido());
    }
}
