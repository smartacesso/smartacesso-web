package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.empresa.Empresa;
import lombok.Builder;

@Builder
public record EmpresaTotemResponse(
        Long id,
        String nome,
        Boolean autoAtendimentoLiberado
) {
    public static EmpresaTotemResponse fromDomain(Empresa empresa) {
        if (empresa == null) {
            return null;
        }
        return EmpresaTotemResponse.builder()
                .id(empresa.getId())
                .nome(empresa.getNome())
                .autoAtendimentoLiberado(Boolean.TRUE.equals(empresa.getAutoAtendimentoLiberado()))
                .build();
    }
}
