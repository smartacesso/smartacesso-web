package br.com.startjob.acesso.core.domain.pedestre;

import br.com.startjob.acesso.core.enumeration.Status;

/**
 * O que muda em todos os pedestres selecionados. Campo nulo não muda.
 *
 * @param trocarEmpresa quando true, empresa, departamento, centro de custo e cargo passam a ser os
 *                      informados (nulos limpam: os antigos são da empresa anterior)
 * @param regra regra nova, já validada; as regras ativas do pedestre são removidas
 */
public record AlteracaoEmLote(
        Status status,
        boolean trocarEmpresa,
        Long idEmpresa,
        Long idDepartamento,
        Long idCentroCusto,
        Long idCargo,
        PedestreRegra regra,
        Boolean sempreLiberado
) {
    public boolean vazia() {
        return status == null && !trocarEmpresa && regra == null && sempreLiberado == null;
    }
}
