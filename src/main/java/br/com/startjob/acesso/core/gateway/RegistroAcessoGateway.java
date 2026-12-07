package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.acesso.LogAcessoEstacao;

import java.util.List;

/**
 * Gravação dos acessos que a estação sobe (BaseEJB.saveRegisterLogs do legado), numa transação:
 * <ul>
 *   <li>sem pedestre: grava uma vez por cliente + equipamento + data + cartão (a estação reenvia lotes);</li>
 *   <li>mesmo pedestre e mesma data: atualiza o NÃO GIROU com o giro, ou ignora;</li>
 *   <li>INDEFINIDO do mesmo pedestre há menos de {@code segundosIndefinido}: o giro completa esse registro;</li>
 *   <li>acesso definido: desconta as mensagens ativas e, na saída, apaga o cartão do visitante de acesso
 *   único ou do último crédito.</li>
 * </ul>
 */
public interface RegistroAcessoGateway {

    /** Pedestre do cliente pelo UNIQUE_ID ou, se não houver, pelo id informado; null se não existir. */
    Long resolverPedestre(Long clienteId, String uniqueId, Long idInformado);

    String uniqueIdDoPedestre(Long idPedestre);

    LogAcessoEstacao.Resultado gravar(Long clienteId, LogAcessoEstacao log, Long idPedestre, long segundosIndefinido);

    /** Nome para o push; null se não houver. */
    String nomeDoPedestre(Long idPedestre);
}
