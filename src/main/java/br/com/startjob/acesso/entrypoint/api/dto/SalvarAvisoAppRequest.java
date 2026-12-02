package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.exception.BusinessException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.Base64;

@Builder
public record SalvarAvisoAppRequest(
        Long id,
        @NotBlank(message = "Título é obrigatório")
        @Size(max = 255, message = "Título deve ter no máximo 255 caracteres")
        String titulo,
        @Size(max = 2000, message = "Descrição deve ter no máximo 2000 caracteres")
        String descricao,
        LocalDateTime dataPublicacao,
        String imagemBase64,
        Boolean removerImagem
) {

    public AvisoApp toDomain() {
        byte[] imagemBytes = Boolean.TRUE.equals(removerImagem) ? null : decodeImagemBase64(imagemBase64);

        return AvisoApp.builder()
                .id(id)
                .titulo(titulo)
                .descricao(descricao)
                .dataPublicacao(dataPublicacao)
                .imagem(imagemBytes)
                .build();
    }

    private static byte[] decodeImagemBase64(String rawBase64) {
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
            throw new BusinessException("Formato de imagem em Base64 inválido.");
        }
    }
}
