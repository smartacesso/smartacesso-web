package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.totem.CadastroTotemInput;
import br.com.startjob.acesso.core.exception.BusinessException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.util.Base64;

@Builder
public record CadastrarVisitanteTotemRequest(
        @NotBlank(message = "CPF é obrigatório")
        @Size(max = 20, message = "CPF deve ter no máximo 20 caracteres")
        String cpf,

        @NotBlank(message = "Nome é obrigatório")
        @Size(max = 255, message = "Nome deve ter no máximo 255 caracteres")
        String nome,

        @NotNull(message = "Empresa visitada é obrigatória")
        Long idEmpresa,

        @Size(max = 300, message = "Observações devem ter no máximo 300 caracteres")
        String observacoes,

        @NotBlank(message = "Foto é obrigatória")
        String fotoBase64
) {
    public CadastroTotemInput toDomain() {
        return CadastroTotemInput.builder()
                .cpf(cpf)
                .nome(nome)
                .idEmpresa(idEmpresa)
                .observacoes(observacoes)
                .foto(decodeFotoBase64(fotoBase64))
                .build();
    }

    private static byte[] decodeFotoBase64(String rawBase64) {
        if (rawBase64 == null || rawBase64.isBlank()) {
            return null;
        }
        String payload = rawBase64.trim();
        int commaIdx = payload.indexOf(',');
        if (commaIdx >= 0) {
            payload = payload.substring(commaIdx + 1).trim();
        }
        if (payload.isEmpty()) {
            return null;
        }
        try {
            return Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Formato de foto em Base64 inválido.");
        }
    }
}
