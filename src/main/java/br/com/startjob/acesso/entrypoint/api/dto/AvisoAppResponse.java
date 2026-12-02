package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.Base64;

@Builder
public record AvisoAppResponse(
        Long id,
        String titulo,
        String descricao,
        LocalDateTime dataPublicacao,
        Boolean possuiImagem,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        String imagemBase64,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        String imagemContentType,
        LocalDateTime dataCriacao,
        LocalDateTime dataAlteracao
) {

    public static AvisoAppResponse fromDomain(AvisoApp domain) {
        if (domain == null) {
            return null;
        }

        boolean possuiImagem = domain.possuiImagem();
        String imagemBase64 = possuiImagem
                ? Base64.getEncoder().encodeToString(domain.getImagem())
                : null;
        String imagemContentType = domain.detectarImagemContentType();

        return AvisoAppResponse.builder()
                .id(domain.getId())
                .titulo(domain.getTitulo())
                .descricao(domain.getDescricao())
                .dataPublicacao(domain.getDataPublicacao())
                .possuiImagem(possuiImagem)
                .imagemBase64(imagemBase64)
                .imagemContentType(imagemContentType)
                .dataCriacao(domain.getDataCriacao())
                .dataAlteracao(domain.getDataAlteracao())
                .build();
    }
}
