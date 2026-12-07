package br.com.startjob.acesso.core.gateway;

import java.util.List;

/**
 * Unique id dos pedestres que ainda não têm (cadastros antigos do legado), como PedestreEJB.garantirUniqueId e
 * preencherUniqueIdsAusentes. Um unique id gravado nunca muda.
 */
public interface UniqueIdPedestreGateway {

    /** O unique id atual do pedestre do cliente, gerando um se faltar; null se o pedestre não for do cliente. */
    String garantir(Long idCliente, Long idPedestre);

    /** Ids dos pedestres do cliente sem unique id (nulo ou vazio). */
    List<Long> semUniqueId(Long idCliente);
}
