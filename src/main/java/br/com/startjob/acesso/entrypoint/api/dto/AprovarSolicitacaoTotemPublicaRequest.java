package br.com.startjob.acesso.entrypoint.api.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record AprovarSolicitacaoTotemPublicaRequest(
        @NotNull(message = "Cliente é obrigatório.")
        Long cliente,
        @NotNull(message = "Token é obrigatório.")
        Long token
) {
}
