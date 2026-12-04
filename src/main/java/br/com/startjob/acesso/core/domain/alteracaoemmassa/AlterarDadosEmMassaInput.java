package br.com.startjob.acesso.core.domain.alteracaoemmassa;

import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AlterarDadosEmMassaInput {

    private List<Long> idsPedestres;
    private boolean selecionarTodosFiltrados;
    private PedestreFiltro filtro;
    private List<Long> idsExcluidos;

    private Long idEmpresa;
    private Long idDepartamento;
    private Long idCentroCusto;
    private Long idCargo;

    /**
     * {@code null} = não alterar, {@code true} = marcar, {@code false} = desmarcar.
     */
    private Boolean sempreLiberado;

    private RegraAlteracaoEmMassaInput regra;
}
