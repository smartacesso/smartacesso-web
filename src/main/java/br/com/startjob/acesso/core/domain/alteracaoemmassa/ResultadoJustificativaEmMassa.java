package br.com.startjob.acesso.core.domain.alteracaoemmassa;

import lombok.Builder;

@Builder
public record ResultadoJustificativaEmMassa(
        int totalAtualizados,
        boolean liberadoImediatamente,
        String mensagem
) {
}
