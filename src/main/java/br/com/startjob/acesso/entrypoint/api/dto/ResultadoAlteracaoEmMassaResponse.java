package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.ResultadoAlteracaoEmMassa;
import lombok.Builder;

@Builder
public record ResultadoAlteracaoEmMassaResponse(
        int totalAtualizados,
        boolean organizacaoAtualizada,
        boolean sempreLiberadoAtualizado,
        boolean regraAtualizada,
        String mensagem
) {
    public static ResultadoAlteracaoEmMassaResponse fromDomain(ResultadoAlteracaoEmMassa domain) {
        if (domain == null) {
            return null;
        }
        return ResultadoAlteracaoEmMassaResponse.builder()
                .totalAtualizados(domain.totalAtualizados())
                .organizacaoAtualizada(domain.organizacaoAtualizada())
                .sempreLiberadoAtualizado(domain.sempreLiberadoAtualizado())
                .regraAtualizada(domain.regraAtualizada())
                .mensagem(domain.mensagem())
                .build();
    }
}
