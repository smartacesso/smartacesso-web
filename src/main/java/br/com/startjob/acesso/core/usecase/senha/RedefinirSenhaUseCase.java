package br.com.startjob.acesso.core.usecase.senha;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.PasswordGateway;
import br.com.startjob.acesso.core.gateway.RedefinicaoSenhaGateway;
import br.com.startjob.acesso.core.usecase.email.NotificacaoEmailUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.HexFormat;

/**
 * "Esqueci minha senha" do painel (LoginController.alterarSenha + alterarDados.xhtml do legado): o usuário informa
 * o e-mail, recebe um link que vale 1 hora e define a nova senha. O token fica no usuário como
 * {@code expiraEmMs:sha256(token)}; o link só leva o token em claro. A resposta ao pedido é sempre a mesma, para
 * não revelar quais e-mails existem.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedefinirSenhaUseCase {

    static final long VALIDADE_MS = 60L * 60L * 1000L;
    static final int MIN_SENHA = 6;
    static final String INVALIDO = "Este link de troca de senha não é válido ou já expirou. Peça um novo.";
    public static final String PEDIDO_RECEBIDO =
            "Se o e-mail estiver cadastrado, você vai receber um link para criar uma nova senha.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RedefinicaoSenhaGateway contas;
    private final PasswordGateway senhas;
    private final NotificacaoEmailUseCase emails;
    private final SmartAcessoProperties properties;
    private final Clock clock;

    public String solicitar(String email) {
        if (email == null || !NotificacaoEmailUseCase.emailValido(email)) {
            throw new BusinessException("Informe um e-mail válido.");
        }
        if (!emails.servidorConfigurado()) {
            log.warn("Pedido de troca de senha sem servidor de e-mail configurado.");
            return PEDIDO_RECEBIDO;
        }
        for (RedefinicaoSenhaGateway.Conta conta : contas.ativosPorEmail(email)) {
            String token = novoToken();
            contas.gravarToken(conta.id(), (clock.millis() + VALIDADE_MS) + ":" + sha256(token));
            String link = base() + "redefinir-senha?id=" + conta.id() + "&token=" + token;
            emails.enviarRedefinicaoSenha(conta.email(), conta.nome(), conta.login(), conta.cliente(), link);
            log.info("Link de troca de senha enviado ao usuário id={}", conta.id());
        }
        return PEDIDO_RECEBIDO;
    }

    /** Confere o link antes de mostrar o formulário. */
    public void conferir(Long id, String token) {
        validar(id, token);
    }

    public void redefinir(Long id, String token, String senha, String confirmacao) {
        if (senha == null || senha.length() < MIN_SENHA) {
            throw new BusinessException("A senha precisa ter pelo menos " + MIN_SENHA + " caracteres.");
        }
        if (!senha.equals(confirmacao)) {
            throw new BusinessException("As senhas não conferem.");
        }
        validar(id, token);
        contas.trocarSenha(id, senhas.hash(senha));
        log.info("Senha redefinida pelo link de e-mail. usuario={}", id);
    }

    private void validar(Long id, String token) {
        if (id == null || token == null || token.isBlank()) {
            throw new BusinessException(INVALIDO);
        }
        String guardado = contas.token(id).orElseThrow(() -> new BusinessException(INVALIDO));
        String[] partes = guardado.split(":", 2);
        if (partes.length != 2) {
            throw new BusinessException(INVALIDO);
        }
        long expira;
        try {
            expira = Long.parseLong(partes[0]);
        } catch (NumberFormatException e) {
            throw new BusinessException(INVALIDO);
        }
        boolean igual = MessageDigest.isEqual(partes[1].getBytes(StandardCharsets.US_ASCII),
                sha256(token.trim()).getBytes(StandardCharsets.US_ASCII));
        if (expira < clock.millis() || !igual) {
            throw new BusinessException(INVALIDO);
        }
    }

    private String base() {
        String b = properties.getLegado().getUrlPublica();
        return b.endsWith("/") ? b : b + "/";
    }

    static String novoToken() {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
