package br.com.startjob.acesso.core.domain.alteracaoemmassa;

import lombok.Builder;

@Builder
public record ResultadoAlteracaoEmMassa(
        int totalAtualizados,
        boolean organizacaoAtualizada,
        boolean sempreLiberadoAtualizado,
        boolean regraAtualizada,
        String mensagem
) {
}
