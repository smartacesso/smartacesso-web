package br.com.startjob.acesso.core.domain.alteracaoemmassa;

import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalvarJustificativaEmMassaInput {

    private List<Long> idsPedestres;
    private boolean selecionarTodosFiltrados;
    private PedestreFiltro filtro;
    private List<Long> idsExcluidos;

    private LocalDateTime dataInicio;
    private LocalDateTime dataFim;
    private String justificativa;
}
