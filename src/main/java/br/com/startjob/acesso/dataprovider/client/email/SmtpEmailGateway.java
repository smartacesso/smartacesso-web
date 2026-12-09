package br.com.startjob.acesso.dataprovider.client.email;

import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.EmailGateway;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * SMTP pelo Spring Mail (spring.mail.*). No legado era a sessão java:jboss/mail/suporte do WildFly.
 * Sem spring.mail.host, fica desligado.
 */
@Slf4j
@Component
public class SmtpEmailGateway implements EmailGateway {

    private final ObjectProvider<JavaMailSender> sender;
    private final String host;
    private final String remetente;

    public SmtpEmailGateway(ObjectProvider<JavaMailSender> sender,
                            @Value("${spring.mail.host:}") String host,
                            @Value("${smartacesso.email.remetente:${spring.mail.username:}}") String remetente) {
        this.sender = sender;
        this.host = host;
        this.remetente = remetente;
    }

    @Override
    public boolean configurado() {
        return host != null && !host.isBlank() && sender.getIfAvailable() != null;
    }

    @Override
    public void enviarHtml(String para, String assunto, String html) {
        JavaMailSender s = sender.getIfAvailable();
        if (s == null || host == null || host.isBlank()) {
            throw new BusinessException("O servidor de e-mail não está configurado.");
        }
        try {
            MimeMessage msg = s.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(msg, false, StandardCharsets.UTF_8.name());
            if (remetente != null && !remetente.isBlank()) {
                h.setFrom(remetente);
            }
            h.setTo(para);
            h.setSubject(assunto);
            h.setText(html, true);
            s.send(msg);
        } catch (MailException | jakarta.mail.MessagingException e) {
            log.warn("Falha ao enviar e-mail para {}: {}", mascarar(para), e.getMessage());
            throw new BusinessException("Não foi possível enviar o e-mail. Verifique o servidor de e-mail da web.");
        }
    }

    static String mascarar(String email) {
        if (email == null) {
            return null;
        }
        int a = email.indexOf('@');
        return a <= 1 ? "***" + (a >= 0 ? email.substring(a) : "") : email.charAt(0) + "***" + email.substring(a);
    }
}
