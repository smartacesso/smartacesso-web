package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.totem.ResultadoCadastroTotem;
import br.com.startjob.acesso.core.enumeration.StatusResultadoTotem;
import lombok.Builder;

@Builder
public record ResultadoCadastroTotemResponse(
        StatusResultadoTotem status,
        String mensagem,
        Long idPedestre,
        Long idSolicitacao,
        String cpf,
        String nome,
        Long idEmpresa,
        String nomeEmpresa
) {
    public static ResultadoCadastroTotemResponse fromDomain(ResultadoCadastroTotem domain) {
        if (domain == null) {
            return null;
        }
        return ResultadoCadastroTotemResponse.builder()
                .status(domain.getStatus())
                .mensagem(domain.getMensagem())
                .idPedestre(domain.getIdPedestre())
                .idSolicitacao(domain.getIdSolicitacao())
                .cpf(domain.getCpf())
                .nome(domain.getNome())
                .idEmpresa(domain.getIdEmpresa())
                .nomeEmpresa(domain.getNomeEmpresa())
                .build();
    }
}
