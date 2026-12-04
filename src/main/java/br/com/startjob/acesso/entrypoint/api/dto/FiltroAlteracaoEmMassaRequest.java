package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import lombok.Builder;

@Builder
public record FiltroAlteracaoEmMassaRequest(
        String matricula,
        String codigoCartaoAcesso,
        String nome,
        String cpf,
        Long idEmpresa,
        Long idDepartamento,
        Long idCentroCusto,
        Long idCargo,
        Status status
) {
    public PedestreFiltro toDomain() {
        return PedestreFiltro.builder()
                .matricula(matricula)
                .codigoCartaoAcesso(codigoCartaoAcesso)
                .nome(nome)
                .cpf(cpf)
                .tipo(TipoPedestre.PEDESTRE)
                .idEmpresa(idEmpresa)
                .idDepartamento(idDepartamento)
                .idCentroCusto(idCentroCusto)
                .idCargo(idCargo)
                .status(status)
                .build();
    }
}
