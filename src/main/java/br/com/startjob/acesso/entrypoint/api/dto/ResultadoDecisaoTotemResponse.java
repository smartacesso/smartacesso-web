package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.enumeration.StatusDecisaoTotem;
import lombok.Builder;

@Builder
public record ResultadoDecisaoTotemResponse(
        StatusDecisaoTotem status,
        String mensagem,
        Long idSolicitacao,
        Long idPedestre,
        String nomeVisitante,
        String cpfVisitante,
        Long idEmpresa,
        String nomeEmpresa
) {
    public static ResultadoDecisaoTotemResponse fromDomain(ResultadoDecisaoTotem domain) {
        if (domain == null) {
            return null;
        }
        return ResultadoDecisaoTotemResponse.builder()
                .status(domain.getStatus())
                .mensagem(domain.getMensagem())
                .idSolicitacao(domain.getIdSolicitacao())
                .idPedestre(domain.getIdPedestre())
                .nomeVisitante(domain.getNomeVisitante())
                .cpfVisitante(domain.getCpfVisitante())
                .idEmpresa(domain.getIdEmpresa())
                .nomeEmpresa(domain.getNomeEmpresa())
                .build();
    }
}
