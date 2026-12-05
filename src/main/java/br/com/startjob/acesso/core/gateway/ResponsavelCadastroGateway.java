package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.responsavel.ResponsavelCadastro;

import java.util.List;
import java.util.Optional;

/** Cadastro de responsáveis e o usuário web (perfil RESPONSAVEL) que o legado cria junto. */
public interface ResponsavelCadastroGateway {

    List<ResponsavelCadastro> listar(Long idCliente, String busca);

    Optional<ResponsavelCadastro> buscar(Long idCliente, Long id);

    /** Outro responsável ativo do cliente com o login, ou usuário web do cliente que não é responsável. */
    boolean loginEmUso(Long idCliente, String login, Long excetoId);

    /**
     * Cria ou altera. {@code senhaCifrada} nula mantém a senha atual. Cria ou atualiza o usuário web
     * do mesmo login com perfil RESPONSAVEL.
     */
    ResponsavelCadastro salvar(Long idCliente, ResponsavelCadastro dados, String senhaCifrada);

    /** Exclusão lógica; limpa login e senha (como o legado) e inativa o usuário web do login. */
    void excluir(Long idCliente, Long id);
}
