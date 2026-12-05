package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.local.Local;

import java.util.List;
import java.util.Optional;

public interface LocalGateway {

    /** Locais ativos do cliente, em ordem de nome, com quantas pessoas apontam para cada um. */
    List<Local> listar(Long idCliente, String nome);

    Optional<Local> buscar(Long idCliente, Long id);

    /** Outro local ativo do cliente com o mesmo nome (sem diferenciar maiúsculas). */
    boolean existeNome(Long idCliente, String nome, Long excetoId);

    /** Cria ou altera. UUID novo quando o local não tem. Marca a data de alteração (sincronismo). */
    Local salvar(Long idCliente, Long id, String nome, List<String> cameras);

    /** Exclusão lógica: a estação recebe o local removido no próximo sincronismo. */
    void excluir(Long idCliente, Long id);
}
