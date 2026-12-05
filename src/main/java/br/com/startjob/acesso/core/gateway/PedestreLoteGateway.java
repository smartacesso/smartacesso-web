package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.pedestre.AlteracaoEmLote;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.util.List;

public interface PedestreLoteGateway {

    /**
     * Aplica a alteração aos pedestres do cliente e do tipo entre os ids. Marca a data de alteração de
     * todos, que é o que as estações usam para baixar o cadastro no sincronismo.
     *
     * @return quantos pedestres foram alterados
     */
    int alterar(Long idCliente, TipoPedestre tipo, List<Long> ids, AlteracaoEmLote alteracao);
}
