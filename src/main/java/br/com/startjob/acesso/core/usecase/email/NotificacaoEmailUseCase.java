package br.com.startjob.acesso.core.usecase.email;

import br.com.startjob.acesso.core.domain.correspondencia.Correspondencia;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CorrespondenciaGateway;
import br.com.startjob.acesso.core.gateway.EmailGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * E-mails que o legado mandava (MailSendUtils): chegada e retirada de correspondência, login do app aprovado e
 * link de cadastro facial. Os avisos saem em segundo plano, depois do commit, e uma falha no SMTP nunca desfaz a
 * operação. Sem servidor de e-mail configurado, os avisos são ignorados.
 */
@Slf4j
@Component
public class NotificacaoEmailUseCase {

    static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final EmailGateway email;
    private final CorrespondenciaGateway correspondencias;
    private final PedestreGateway pedestres;
    private final ExecutorService fila = Executors.newVirtualThreadPerTaskExecutor();

    public NotificacaoEmailUseCase(EmailGateway email, CorrespondenciaGateway correspondencias,
                                   PedestreGateway pedestres) {
        this.email = email;
        this.correspondencias = correspondencias;
        this.pedestres = pedestres;
    }

    @PreDestroy
    void parar() {
        fila.shutdown();
    }

    public void correspondenciaRecebida(Long idCorrespondencia) {
        avisar("correspondência recebida", () -> correspondencia(idCorrespondencia).ifPresent(c -> {
            Pedestre d = destinatario(c);
            if (d == null) {
                return;
            }
            String html = saudacao(d.getNome())
                    + "<p>Uma nova correspondência chegou para você e está aguardando retirada na portaria.</p>"
                    + caixa("#22c55e", "Detalhes da entrega",
                    "Tipo: " + esc(tipo(c)) + "<br/>Rastreio: " + esc(vazio(c.getCodigoRastreio(), "Não informado"))
                            + "<br/>Recebida em: " + data(c.getDataRecebimento()))
                    + "<p>Leve um documento de identificação para retirar.</p>";
            email.enviarHtml(d.getEmail().trim(), "Nova correspondência na portaria", pagina(html));
        }));
    }

    public void correspondenciaRetirada(Long idCorrespondencia) {
        avisar("correspondência retirada", () -> correspondencia(idCorrespondencia).ifPresent(c -> {
            Pedestre d = destinatario(c);
            if (d == null) {
                return;
            }
            String html = saudacao(d.getNome())
                    + "<p>Sua correspondência foi retirada na portaria.</p>"
                    + caixa("#3b82f6", "Comprovante de retirada",
                    "Item: " + esc(tipo(c)) + "<br/>Entregue para: <b>" + esc(vazio(c.getNomeQuemRetirou(), "-"))
                            + "</b><br/>Documento: " + esc(vazio(c.getDocumentoQuemRetirou(), "-"))
                            + "<br/>Data e hora: " + data(c.getDataRetirada()))
                    + "<p><i>Se você não reconhece esta retirada, fale com a administração.</i></p>";
            email.enviarHtml(d.getEmail().trim(), "Correspondência retirada na portaria", pagina(html));
        }));
    }

    /** {@code emailSolicitado} é o informado no pedido; se vazio, vale o do cadastro. */
    public void loginAppAprovado(Long idPedestre, String emailSolicitado, String login) {
        avisar("login do app aprovado", () -> {
            Pedestre p = idPedestre == null ? null : pedestres.findById(idPedestre).orElse(null);
            String para = valido(emailSolicitado) ? emailSolicitado.trim()
                    : p != null && valido(p.getEmail()) ? p.getEmail().trim() : null;
            if (para == null) {
                return;
            }
            String html = saudacao(p == null ? null : p.getNome())
                    + "<p>Seu pedido de acesso ao aplicativo foi <b>aprovado</b>.</p>"
                    + caixa("#3b82f6", "Dados de acesso",
                    "Login: <b>" + esc(vazio(login, "")) + "</b><br/>Senha: a mesma que você cadastrou no aplicativo.")
                    + "<p>Você já pode entrar no aplicativo.</p>";
            email.enviarHtml(para, "Acesso ao aplicativo aprovado", pagina(html));
        });
    }

    /** Falha cedo, antes de gerar o link, quando a web não tem servidor de e-mail. */
    public void exigirServidor() {
        if (!email.configurado()) {
            throw new BusinessException("O servidor de e-mail não está configurado na web. "
                    + "Gere o link e envie pelo WhatsApp.");
        }
    }

    /**
     * Envia na hora o link de cadastro facial (a estação mostra o resultado).
     *
     * @return o e-mail mascarado para onde foi enviado
     */
    public String enviarLinkFacial(String para, String nome, String unidade, String url, long validadeDias) {
        if (!valido(para)) {
            throw new BusinessException("O cadastro não tem um e-mail válido.");
        }
        exigirServidor();
        String prazo = validadeDias == 1 ? "1 dia" : validadeDias + " dias";
        String html = saudacao(nome)
                + "<p>" + esc(vazio(unidade, "A portaria")) + " pediu o cadastro da sua foto para a entrada por "
                + "reconhecimento facial.</p>"
                + "<p style=\"margin:20px 0\"><a href=\"" + esc(url) + "\" style=\"background:#2563eb;color:#fff;"
                + "padding:12px 20px;border-radius:8px;text-decoration:none;display:inline-block\">"
                + "Cadastrar minha foto</a></p>"
                + "<p style=\"color:#64748b;font-size:13px\">O link vale por " + prazo + ". Se o botão não abrir, "
                + "copie este endereço no navegador:<br/>" + esc(url) + "</p>";
        email.enviarHtml(para.trim(), "Cadastro facial - " + vazio(unidade, "Smart Acesso"), pagina(html));
        return mascarar(para.trim());
    }

    public boolean servidorConfigurado() {
        return email.configurado();
    }

    public static boolean emailValido(String e) {
        return valido(e);
    }

    /** Link de troca de senha do painel. Falha de SMTP só vai ao log: a resposta ao pedido não muda. */
    public void enviarRedefinicaoSenha(String para, String nome, String login, String cliente, String url) {
        if (!valido(para)) {
            return;
        }
        String html = saudacao(nome)
                + "<p>Recebemos um pedido para criar uma nova senha de acesso ao painel"
                + (cliente == null || cliente.isBlank() ? "" : " de <b>" + esc(cliente.trim()) + "</b>") + ".</p>"
                + "<p>Login: <b>" + esc(vazio(login, "-")) + "</b></p>"
                + "<p style=\"margin:20px 0\"><a href=\"" + esc(url) + "\" style=\"background:#2563eb;color:#fff;"
                + "padding:12px 20px;border-radius:8px;text-decoration:none;display:inline-block\">"
                + "Criar nova senha</a></p>"
                + "<p style=\"color:#64748b;font-size:13px\">O link vale por 1 hora. Se você não pediu a troca, "
                + "ignore este e-mail: sua senha continua a mesma.</p>";
        try {
            email.enviarHtml(para.trim(), "Troca de senha do painel", pagina(html));
        } catch (RuntimeException e) {
            log.warn("E-mail de troca de senha não enviado: {}", e.getMessage());
        }
    }

    private void avisar(String oQue, Runnable envio) {
        if (!email.configurado()) {
            return;
        }
        Runnable tarefa = () -> fila.execute(() -> {
            try {
                envio.run();
            } catch (RuntimeException e) {
                log.warn("E-mail de {} não enviado: {}", oQue, e.getMessage());
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    tarefa.run();
                }
            });
        } else {
            tarefa.run();
        }
    }

    private java.util.Optional<Correspondencia> correspondencia(Long id) {
        return id == null ? java.util.Optional.empty() : correspondencias.findById(id);
    }

    private Pedestre destinatario(Correspondencia c) {
        if (c.getDestinatario() == null || c.getDestinatario().getId() == null) {
            return null;
        }
        Pedestre d = pedestres.findById(c.getDestinatario().getId()).orElse(null);
        return d != null && valido(d.getEmail()) ? d : null;
    }

    static boolean valido(String e) {
        return e != null && EMAIL.matcher(e.trim()).matches();
    }

    static String mascarar(String e) {
        int a = e.indexOf('@');
        return a <= 1 ? "***" + e.substring(Math.max(a, 0)) : e.charAt(0) + "***" + e.substring(a);
    }

    private static String tipo(Correspondencia c) {
        return vazio(c.getTipo(), "Volume");
    }

    private static String data(LocalDateTime d) {
        return d == null ? "-" : DATA_HORA.format(d);
    }

    private static String saudacao(String nome) {
        return "<p>" + (nome == null || nome.isBlank() ? "Olá," : "Olá, <b>" + esc(nome.trim()) + "</b>.") + "</p>";
    }

    private static String caixa(String cor, String titulo, String corpo) {
        return "<div style=\"background:#f8fafc;padding:14px;border-left:4px solid " + cor + ";margin:16px 0\">"
                + "<b>" + titulo + "</b><br/>" + corpo + "</div>";
    }

    private static String pagina(String corpo) {
        return "<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:560px;margin:0 auto;color:#0f172a;"
                + "font-size:15px;line-height:1.5\">" + corpo + "</div>";
    }

    private static String vazio(String s, String padrao) {
        return s == null || s.isBlank() ? padrao : s.trim();
    }

    static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
