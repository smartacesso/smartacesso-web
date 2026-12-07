package br.com.startjob.acesso.core.gateway;

import java.util.List;

/** Pedestres ativos e não removidos do cliente com um dado (checkDuplicates do legado). */
public interface DuplicidadeEstacaoGateway {

    /** Campo: CPF, RG ou MATRICULA. Cada item: id e idTemp do pedestre. */
    List<Long[]> ativosCom(Long idCliente, String campo, List<String> valores);

    /** Pelo cartão sem zeros à esquerda. */
    List<Long[]> ativosComCartao(Long idCliente, String cartaoNormalizado);
}
