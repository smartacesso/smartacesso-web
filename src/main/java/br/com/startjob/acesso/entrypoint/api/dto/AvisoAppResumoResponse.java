package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoAppResumo;
import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record AvisoAppResumoResponse(
        Long id,
        String titulo,
        String descricao,
        LocalDateTime dataPublicacao,
        Boolean possuiImagem,
        LocalDateTime dataCriacao,
        LocalDateTime dataAlteracao
) {

    public static AvisoAppResumoResponse fromDomain(AvisoAppResumo domain) {
        if (domain == null) {
            return null;
        }

        return AvisoAppResumoResponse.builder()
                .id(domain.getId())
                .titulo(domain.getTitulo())
                .descricao(domain.getDescricao())
                .dataPublicacao(domain.getDataPublicacao())
                .possuiImagem(Boolean.TRUE.equals(domain.getPossuiImagem()))
                .dataCriacao(domain.getDataCriacao())
                .dataAlteracao(domain.getDataAlteracao())
                .build();
    }
}
