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

    /** Se o cliente tem pedido de login do app aguardando aprovação com o login (já em minúsculas). */
    boolean pedidoPendentePorLogin(Long idCliente, String login);

    /** Se o cliente tem pedido de login do app aguardando aprovação com o e-mail (já em minúsculas). */
    boolean pedidoPendentePorEmail(Long idCliente, String email);

    /** Primeira pessoa do cliente com o e-mail (removida ou não, como o findByEmailAndIdCliente do legado). */
    Optional<PessoaComEmail> pessoaPorEmail(Long idCliente, String email);

    /** Grava o pedido APP_LOGIN aguardando aprovação (AppLoginAprovacaoService.gravarSolicitacao do legado). */
    void gravarPedido(Long idCliente, String nome, String email, String login, String senhaCifrada, Long idSugerido);

    /** Conta do app do pedestre do cliente, para /me e /credenciais. */
    Optional<ContaApp> conta(Long idPedestre, Long idCliente);

    /** Troca login e/ou senha (nulos ficam como estão) e marca a alteração para as estações. */
    void atualizarCredenciais(Long idPedestre, String login, String senhaCifrada);

    record PessoaSugerida(Long id, String nome, String matricula) {
    }

    record PessoaComEmail(Long id, boolean temAcessoApp) {
    }

    record ContaApp(Long id, String nome, String login, String senha, String unidade) {
    }
}
