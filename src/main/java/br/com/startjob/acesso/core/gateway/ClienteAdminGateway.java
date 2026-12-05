package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.cliente.ClienteAdmin;

import java.util.List;
import java.util.Optional;

public interface ClienteAdminGateway {

    List<ClienteAdmin> listar(String busca);

    Optional<ClienteAdmin> buscar(Long id);

    /** Unidade organizacional de quem está logado, para a regra de unidade mestre. */
    Optional<String> unidadeDoCliente(Long idCliente);

    boolean unidadeEmUso(String unidade, Long excetoId);

    boolean emailEmUso(String email, Long excetoId);

    /** Login de usuário ativo do cliente (qualquer perfil) ou de estação ativa do cliente. */
    boolean loginEmUso(Long idCliente, String login);

    /** Cria ou altera o cliente e troca os planos (os que saíram ficam removidos). */
    ClienteAdmin salvar(ClienteAdmin dados);

    /** Cria o administrador da unidade ou troca login e senha do existente. */
    void definirAdministrador(Long idCliente, String login, String senhaCifrada);

    /** Exclusão lógica, como o legado. */
    void excluir(Long id);
}
