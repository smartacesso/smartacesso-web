package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.ResultadoJustificativaEmMassa;
import lombok.Builder;

@Builder
public record ResultadoJustificativaEmMassaResponse(
        int totalAtualizados,
        boolean liberadoImediatamente,
        String mensagem
) {
    public static ResultadoJustificativaEmMassaResponse fromDomain(ResultadoJustificativaEmMassa domain) {
        if (domain == null) {
            return null;
        }
        return ResultadoJustificativaEmMassaResponse.builder()
                .totalAtualizados(domain.totalAtualizados())
                .liberadoImediatamente(domain.liberadoImediatamente())
                .mensagem(domain.mensagem())
                .build();
    }
}
