package br.com.startjob.acesso.entrypoint.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder
public record RecusarSolicitacaoTotemPublicaRequest(
        @NotNull(message = "Cliente é obrigatório.")
        Long cliente,
        @NotNull(message = "Token é obrigatório.")
        Long token,
        @NotBlank(message = "Informe o motivo da recusa.")
        @Size(max = 500, message = "Motivo da recusa deve ter no máximo 500 caracteres.")
        String motivoRecusa
) {
}
