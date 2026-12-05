package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.domain.relatorio.Presenca;
import br.com.startjob.acesso.core.domain.relatorio.ResumoPortaria;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.time.LocalDateTime;
import java.util.List;

public record PortariaResponse(
        LocalDateTime atualizadoEm,
        List<PresencaResponse> dentro,
        long dentroTotal,
        long visitantesDentro,
        List<PresencaResponse> semSaida,
        long semSaidaTotal,
        int diasSemSaida,
        long negadosHoje,
        List<ContagemResponse> motivosNegacao,
        List<AcessoLinhaResponse> ultimasNegacoes,
        long naoGirou,
        int horasNaoGirou,
        List<AcessoLinhaResponse> ultimosNaoGirou,
        LocalDateTime ultimoRegistroRecebido
) {
    public record PresencaResponse(Long idPedestre, String nome, OrigemAcesso origem, String matricula,
                                   String empresa, LocalDateTime entrada, String equipamento, String local,
                                   long minutos) {
        static PresencaResponse from(Presenca p) {
            OrigemAcesso origem = TipoPedestre.VISITANTE.equals(p.tipoPedestre())
                    ? OrigemAcesso.VISITANTE : OrigemAcesso.PEDESTRE;
            return new PresencaResponse(p.idPedestre(), p.nome(), origem, p.matricula(), p.empresa(),
                    p.entrada(), p.equipamento(), p.local(), p.minutos());
        }
    }

    public static PortariaResponse from(ResumoPortaria r) {
        return new PortariaResponse(
                r.atualizadoEm(),
                r.dentro().stream().map(PresencaResponse::from).toList(),
                r.dentroTotal(),
                r.visitantesDentro(),
                r.semSaida().stream().map(PresencaResponse::from).toList(),
                r.semSaidaTotal(),
                r.diasSemSaida(),
                r.negadosHoje(),
                r.motivosNegacao().stream().map(ContagemResponse::from).toList(),
                r.ultimasNegacoes().stream().map(AcessoLinhaResponse::from).toList(),
                r.naoGirou(),
                r.horasNaoGirou(),
                r.ultimosNaoGirou().stream().map(AcessoLinhaResponse::from).toList(),
                r.ultimoRegistroRecebido());
    }
}
