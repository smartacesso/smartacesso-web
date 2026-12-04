package br.com.startjob.acesso.core.domain.alteracaoemmassa;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegraAlteracaoEmMassaInput {

    private Long idRegra;
    private LocalDate validade;
    private Long qtdeDeCreditos;
    private Long qtdeTotalDeCreditos;
    private Long diasValidadeCredito;
    private LocalDate dataInicioPeriodo;
    private LocalDate dataFimPeriodo;
    private LocalDate dataInicioEscala3_3;
}
