package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.pedestre.AlteracaoEmLote;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.time.LocalDate;
import java.util.List;

/**
 * Alteração em lote. Campo nulo não muda.
 *
 * @param trocarEmpresa true para gravar empresa, departamento, centro de custo e cargo informados
 * @param regra regra nova; substitui as regras ativas dos selecionados
 */
public record AlteracaoEmLoteRequest(
        TipoPedestre tipo,
        List<Long> ids,
        Status status,
        Boolean trocarEmpresa,
        Long idEmpresa,
        Long idDepartamento,
        Long idCentroCusto,
        Long idCargo,
        RegraRequest regra,
        Boolean sempreLiberado
) {
    /** Validade, créditos e período vazios usam os da regra. */
    public record RegraRequest(Long idRegra, LocalDate validade, Long qtdeDeCreditos, Long diasValidadeCredito,
                               LocalDate dataInicioPeriodo, LocalDate dataFimPeriodo) {
    }

    public AlteracaoEmLote toDomain() {
        PedestreRegra pr = null;
        if (regra != null) {
            pr = PedestreRegra.builder()
                    .regra(regra.idRegra() == null ? null : Regra.builder().id(regra.idRegra()).build())
                    .validade(regra.validade())
                    .qtdeDeCreditos(regra.qtdeDeCreditos())
                    .diasValidadeCredito(regra.diasValidadeCredito())
                    .dataInicioPeriodo(regra.dataInicioPeriodo())
                    .dataFimPeriodo(regra.dataFimPeriodo())
                    .build();
        }
        return new AlteracaoEmLote(status, Boolean.TRUE.equals(trocarEmpresa), idEmpresa, idDepartamento,
                idCentroCusto, idCargo, pr, sempreLiberado);
    }
}
