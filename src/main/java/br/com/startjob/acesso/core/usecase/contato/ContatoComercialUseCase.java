package br.com.startjob.acesso.core.usecase.contato;

import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.EmailGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * Formulário "Fale conosco" da página inicial pública: manda o pedido de contato para o e-mail comercial
 * (smartacesso.email.contato). Nada é gravado no banco. O envio é síncrono para a pessoa saber se deu certo.
 */
@Slf4j
@Component
public class ContatoComercialUseCase {

    static final int MAX_NOME = 120;
    static final int MAX_TELEFONE = 40;
    static final int MAX_EMAIL = 160;
    static final int MAX_MENSAGEM = 2000;

    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private static final Pattern DIGITOS = Pattern.compile("\\d");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final EmailGateway email;
    private final String destino;

    public ContatoComercialUseCase(EmailGateway email,
                                   @Value("${smartacesso.email.contato:contato@smartempresarial.com.br}") String destino) {
        this.email = email;
        this.destino = destino;
    }

    public record Pedido(String nome, String telefone, String email, String mensagem, String site) {
    }

    /**
     * @return falso quando o pedido foi descartado como robô (campo oculto preenchido): a resposta para quem
     * enviou é a mesma, para o robô não aprender a contornar.
     */
    public boolean enviar(Pedido p) {
        if (p == null) {
            throw new BusinessException("Preencha nome e telefone.");
        }
        if (p.site() != null && !p.site().isBlank()) {
            log.info("Contato descartado: campo oculto preenchido");
            return false;
        }
        String nome = limpo(p.nome());
        String telefone = limpo(p.telefone());
        String mail = limpo(p.email());
        String mensagem = p.mensagem() == null ? "" : p.mensagem().trim();

        if (nome.length() < 2) {
            throw new BusinessException("Informe seu nome.");
        }
        if (DIGITOS.matcher(telefone).results().count() < 8) {
            throw new BusinessException("Informe um WhatsApp ou telefone com DDD.");
        }
        if (!mail.isEmpty() && !EMAIL.matcher(mail).matches()) {
            throw new BusinessException("O e-mail informado não é válido.");
        }
        if (nome.length() > MAX_NOME || telefone.length() > MAX_TELEFONE || mail.length() > MAX_EMAIL
                || mensagem.length() > MAX_MENSAGEM) {
            throw new BusinessException("Algum campo passou do tamanho permitido.");
        }
        if (!email.configurado()) {
            throw new BusinessException("O envio está indisponível agora. Escreva para " + destino + ".");
        }

        String html = "<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:560px;margin:0 auto;color:#0f172a;"
                + "font-size:15px;line-height:1.5\">"
                + "<p>Novo pedido de contato pela página do Smart Acesso.</p>"
                + "<div style=\"background:#f8fafc;padding:14px;border-left:4px solid #0e3271;margin:16px 0\">"
                + "<b>Nome:</b> " + esc(nome) + "<br/>"
                + "<b>WhatsApp/telefone:</b> " + esc(telefone) + "<br/>"
                + "<b>E-mail:</b> " + (mail.isEmpty() ? "não informado" : esc(mail)) + "<br/>"
                + "<b>Recebido em:</b> " + LocalDateTime.now().format(DATA_HORA)
                + "</div>"
                + (mensagem.isEmpty() ? "" : "<p><b>Mensagem:</b><br/>" + esc(mensagem).replace("\n", "<br/>") + "</p>")
                + "</div>";
        try {
            email.enviarHtml(destino, "Contato pelo site - " + nome, html);
        } catch (BusinessException e) {
            throw new BusinessException("Não foi possível enviar agora. Tente de novo ou escreva para " + destino + ".");
        }
        return true;
    }

    public String destino() {
        return destino;
    }

    /** Uma linha só: quebra de linha no nome viraria cabeçalho no assunto do e-mail. */
    static String limpo(String s) {
        return s == null ? "" : s.replaceAll("[\\r\\n\\t]+", " ").trim();
    }

    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
