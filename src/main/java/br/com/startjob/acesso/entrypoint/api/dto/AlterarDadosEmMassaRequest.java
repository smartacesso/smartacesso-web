package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.AlterarDadosEmMassaInput;
import jakarta.validation.Valid;
import lombok.Builder;

import java.util.List;

@Builder
public record AlterarDadosEmMassaRequest(
        List<Long> idsPedestres,
        Boolean selecionarTodosFiltrados,
        FiltroAlteracaoEmMassaRequest filtro,
        List<Long> idsExcluidos,
        Long idEmpresa,
        Long idDepartamento,
        Long idCentroCusto,
        Long idCargo,
        Boolean sempreLiberado,
        @Valid
        RegraAlteracaoEmMassaRequest regra
) {
    public AlterarDadosEmMassaInput toDomain() {
        return AlterarDadosEmMassaInput.builder()
                .idsPedestres(idsPedestres)
                .selecionarTodosFiltrados(Boolean.TRUE.equals(selecionarTodosFiltrados))
                .filtro(filtro != null ? filtro.toDomain() : null)
                .idsExcluidos(idsExcluidos)
                .idEmpresa(idEmpresa)
                .idDepartamento(idDepartamento)
                .idCentroCusto(idCentroCusto)
                .idCargo(idCargo)
                .sempreLiberado(sempreLiberado)
                .regra(regra != null ? regra.toDomain() : null)
                .build();
    }
}
