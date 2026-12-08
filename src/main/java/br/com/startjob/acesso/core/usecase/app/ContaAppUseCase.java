package br.com.startjob.acesso.core.usecase.app;

import br.com.startjob.acesso.core.exception.AppApiException;
import br.com.startjob.acesso.core.gateway.ClienteGateway;
import br.com.startjob.acesso.core.gateway.LoginAppGateway;
import br.com.startjob.acesso.core.gateway.LoginAppGateway.ContaApp;
import br.com.startjob.acesso.core.gateway.LoginAppGateway.PessoaComEmail;
import br.com.startjob.acesso.entrypoint.api.security.password.PasswordHasher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Conta do app: /me, /credenciais e /solicitar-login do AppRequestService do legado. Senhas novas saem em
 * PBKDF2, que o legado também confere (EncryptionUtils.passwordMatches).
 */
@Component
@RequiredArgsConstructor
public class ContaAppUseCase {

    private final LoginAppGateway contas;
    private final ClienteGateway clientes;
    private final PasswordHasher passwordHasher;

    public record Usuario(Long id, String nome, String cliente, String perfil, String login) {
    }

    public record Credenciais(String message, String login) {
    }

    public Usuario me(Long pedestreId, Long clienteId, String perfil) {
        ContaApp c = conta(pedestreId, clienteId);
        String nome = c.nome() != null && !c.nome().isBlank() ? c.nome().trim() : c.login();
        return new Usuario(c.id(), nome, c.unidade(), perfil, c.login());
    }

    public Credenciais alterarCredenciais(Long pedestreId, Long clienteId, String senhaAtual, String login,
                                          String novaSenha, String confirmarSenha) {
        if (senhaAtual == null || senhaAtual.isEmpty()) {
            throw AppApiException.invalido("Informe a senha atual.", "INVALID_PARAMS");
        }
        ContaApp c = conta(pedestreId, clienteId);
        if (c.senha() == null || !passwordHasher.matches(senhaAtual, c.senha())) {
            throw AppApiException.invalido("Senha atual inválida.", "INVALID_PASSWORD");
        }
        String loginInformado = trimToNull(login);
        String nova = novaSenha != null ? novaSenha.trim() : "";
        String confirmar = confirmarSenha != null ? confirmarSenha.trim() : "";
        String loginAtual = c.login() != null ? c.login().trim() : "";
        if (loginInformado == null) {
            throw AppApiException.invalido("Informe o login.", "INVALID_LOGIN");
        }
        boolean mudaLogin = !loginInformado.equalsIgnoreCase(loginAtual);
        boolean mudaSenha = !nova.isEmpty();
        if (!mudaLogin && !mudaSenha) {
            throw AppApiException.invalido("Informe um novo login ou uma nova senha.", "NO_CHANGES");
        }
        if (mudaLogin && loginInformado.length() < 3) {
            throw AppApiException.invalido("O login deve ter pelo menos 3 caracteres.", "INVALID_LOGIN");
        }
        if (mudaSenha) {
            if (nova.length() < 6) {
                throw AppApiException.invalido("A senha deve ter pelo menos 6 caracteres.", "INVALID_PASSWORD");
            }
            if (!nova.equals(confirmar)) {
                throw AppApiException.invalido("A confirmação da senha não confere.", "PASSWORD_MISMATCH");
            }
        }
        String loginSalvar = null;
        if (mudaLogin) {
            loginSalvar = loginInformado.toLowerCase();
            String l = loginSalvar;
            contas.idPorLogin(l).filter(outro -> !outro.equals(c.id())).ifPresent(outro -> {
                throw new AppApiException(409, "Este login já está em uso.", "LOGIN_IN_USE");
            });
            if (contas.pedidoPendentePorLogin(clienteId, l)) {
                throw new AppApiException(409, "Já existe uma solicitação pendente com este login.", "LOGIN_PENDING");
            }
        }
        contas.atualizarCredenciais(c.id(), loginSalvar, mudaSenha ? passwordHasher.hash(nova) : null);
        String message = mudaLogin && mudaSenha ? "Login e senha atualizados."
                : mudaLogin ? "Login atualizado." : "Senha atualizada.";
        return new Credenciais(message, loginSalvar != null ? loginSalvar : loginAtual);
    }

    /** Pede acesso ao app; a gestão aprova na web ou no desktop. */
    public void solicitarLogin(String organizacao, String nome, String email, String login, String senha) {
        String org = trimToNull(organizacao);
        String n = trimToNull(nome);
        String e = trimToNull(email);
        String l = trimToNull(login);
        String s = senha != null ? senha.trim() : null;
        if (org == null || n == null || e == null || l == null || s == null || s.isEmpty()) {
            throw AppApiException.invalido("Preencha organização, nome, e-mail, login e senha.", "INVALID_PARAMS");
        }
        if (!emailValido(e)) {
            throw AppApiException.invalido("Informe um e-mail válido.", "INVALID_EMAIL");
        }
        if (l.length() < 3) {
            throw AppApiException.invalido("O login deve ter pelo menos 3 caracteres.", "INVALID_LOGIN");
        }
        if (s.length() < 6) {
            throw AppApiException.invalido("A senha deve ter pelo menos 6 caracteres.", "INVALID_PASSWORD");
        }
        Long cliente = clientes.idPorUnidade(org)
                .orElseThrow(() -> AppApiException.invalido("Organização não encontrada.", "INVALID_CLIENT"));
        String loginNorm = l.toLowerCase();
        String emailNorm = e.toLowerCase();
        if (contas.idPorLogin(loginNorm).isPresent()) {
            throw new AppApiException(409, "Este login já está em uso.", "LOGIN_IN_USE");
        }
        if (contas.pedidoPendentePorLogin(cliente, loginNorm)) {
            throw new AppApiException(409, "Já existe uma solicitação pendente com este login.", "LOGIN_PENDING");
        }
        if (contas.pedidoPendentePorEmail(cliente, emailNorm)) {
            throw new AppApiException(409, "Já existe uma solicitação pendente com este e-mail.", "EMAIL_PENDING");
        }
        PessoaComEmail sugerido = contas.pessoaPorEmail(cliente, emailNorm).orElse(null);
        if (sugerido != null && sugerido.temAcessoApp()) {
            throw new AppApiException(409, "Este e-mail já possui acesso ao aplicativo. Faça login.", "EMAIL_HAS_LOGIN");
        }
        contas.gravarPedido(cliente, n, emailNorm, loginNorm, passwordHasher.hash(s),
                sugerido == null ? null : sugerido.id());
    }

    private ContaApp conta(Long pedestreId, Long clienteId) {
        return contas.conta(pedestreId, clienteId)
                .orElseThrow(() -> AppApiException.naoEncontrado("Usuário não encontrado"));
    }

    private static String trimToNull(String v) {
        if (v == null) {
            return null;
        }
        String t = v.trim();
        return t.isEmpty() ? null : t;
    }

    private static boolean emailValido(String email) {
        int at = email.indexOf('@');
        int dot = email.lastIndexOf('.');
        return at > 0 && dot > at + 1 && dot < email.length() - 1;
    }
}
