package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.SalvarJustificativaEmMassaInput;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.List;

@Builder
public record SalvarJustificativaEmMassaRequest(
        List<Long> idsPedestres,
        Boolean selecionarTodosFiltrados,
        FiltroAlteracaoEmMassaRequest filtro,
        List<Long> idsExcluidos,
        @NotNull(message = "Informe a data de início")
        LocalDateTime dataInicio,
        @NotNull(message = "Informe a data de fim")
        LocalDateTime dataFim,
        String justificativa
) {
    public SalvarJustificativaEmMassaInput toDomain() {
        return SalvarJustificativaEmMassaInput.builder()
                .idsPedestres(idsPedestres)
                .selecionarTodosFiltrados(Boolean.TRUE.equals(selecionarTodosFiltrados))
                .filtro(filtro != null ? filtro.toDomain() : null)
                .idsExcluidos(idsExcluidos)
                .dataInicio(dataInicio)
                .dataFim(dataFim)
                .justificativa(justificativa)
                .build();
    }
}
