package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.totem.VerificacaoCpfTotem;
import lombok.Builder;

@Builder
public record VerificacaoCpfTotemResponse(
        boolean existe,
        boolean visitante,
        Long idPedestre,
        String nome,
        Long idEmpresa,
        String empresaVisitada
) {
    public static VerificacaoCpfTotemResponse fromDomain(VerificacaoCpfTotem domain) {
        if (domain == null) {
            return null;
        }
        return VerificacaoCpfTotemResponse.builder()
                .existe(domain.isExiste())
                .visitante(domain.isVisitante())
                .idPedestre(domain.getIdPedestre())
                .nome(domain.getNome())
                .idEmpresa(domain.getIdEmpresa())
                .empresaVisitada(domain.getEmpresaVisitada())
                .build();
    }
}
