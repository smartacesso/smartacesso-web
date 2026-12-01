package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.Base64;

@Builder
public record AprovacaoTotemPublicaResponse(
        Long id,
        String nomeVisitante,
        String cpfVisitante,
        String nomeEmpresa,
        String observacaoTotem,
        LocalDateTime dataCriacao,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        String fotoBase64,
        Boolean possuiFoto
) {
    public static AprovacaoTotemPublicaResponse fromDomain(CadastroExterno domain) {
        if (domain == null) {
            return null;
        }

        boolean possuiFoto = domain.getPrimeiraFoto() != null && domain.getPrimeiraFoto().length > 0;
        String fotoBase64 = possuiFoto
                ? Base64.getEncoder().encodeToString(domain.getPrimeiraFoto())
                : null;

        return AprovacaoTotemPublicaResponse.builder()
                .id(domain.getId())
                .nomeVisitante(domain.getNomeVisitante())
                .cpfVisitante(domain.getCpfVisitante())
                .nomeEmpresa(domain.getEmpresa() != null ? domain.getEmpresa().getNome() : null)
                .observacaoTotem(domain.getObservacaoTotem())
                .dataCriacao(domain.getDataCriacao())
                .fotoBase64(fotoBase64)
                .possuiFoto(possuiFoto)
                .build();
    }
}
