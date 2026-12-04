package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.RegraAlteracaoEmMassaInput;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

import java.time.LocalDate;

@Builder
public record RegraAlteracaoEmMassaRequest(
        @NotNull(message = "O identificador da regra é obrigatório")
        Long idRegra,
        LocalDate validade,
        @Min(value = 0, message = "A quantidade de créditos deve ser maior ou igual a zero")
        Long qtdeDeCreditos,
        @Min(value = 0, message = "Os dias de validade de crédito devem ser maiores ou iguais a zero")
        Long diasValidadeCredito,
        LocalDate dataInicioPeriodo,
        LocalDate dataFimPeriodo,
        LocalDate dataInicioEscala3_3
) {
    public RegraAlteracaoEmMassaInput toDomain() {
        return RegraAlteracaoEmMassaInput.builder()
                .idRegra(idRegra)
                .validade(validade)
                .qtdeDeCreditos(qtdeDeCreditos)
                .diasValidadeCredito(diasValidadeCredito)
                .dataInicioPeriodo(dataInicioPeriodo)
                .dataFimPeriodo(dataFimPeriodo)
                .dataInicioEscala3_3(dataInicioEscala3_3)
                .build();
    }
}
