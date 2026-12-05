package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;

import java.util.Optional;

/** O lado do cadastro na aprovação de login do aplicativo. */
public interface LoginAppGateway {

    /** Pessoa que já usa o login, em qualquer cliente (o login do app é único no sistema). */
    Optional<Long> idPorLogin(String login);

    /** Pessoa ativa do cliente com o e-mail, para sugerir o vínculo. */
    Optional<PessoaSugerida> sugerirPorEmail(Long idCliente, String email);

    /** Se a pessoa existe, não foi removida e é do cliente. */
    boolean pertenceAoCliente(Long idPedestre, Long idCliente);

    /**
     * Grava login, senha (já cifrada, como veio do app) e perfil. O e-mail só entra se o cadastro não
     * tiver. Marca a data de alteração, para a estação receber o cadastro no próximo sincronismo.
     */
    void vincular(Long idPedestre, String login, String senhaCifrada, PerfilAcessoApp perfil, String email);

    record PessoaSugerida(Long id, String nome, String matricula) {
    }
}
