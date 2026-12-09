package br.com.startjob.acesso.core.gateway;

import java.util.List;
import java.util.Optional;

/** Dados mínimos do usuário web para o "esqueci minha senha" (coluna TOKEN do usuário, como no legado). */
public interface RedefinicaoSenhaGateway {

    record Conta(Long id, String nome, String login, String email, String cliente, String unidade) {
    }

    /** Usuários ativos, não removidos, com este e-mail (sem diferenciar maiúsculas). */
    List<Conta> ativosPorEmail(String email);

    void gravarToken(Long idUsuario, String token);

    Optional<String> token(Long idUsuario);

    /** Grava o hash da nova senha e apaga o token. */
    void trocarSenha(Long idUsuario, String hash);
}
