package br.com.startjob.acesso.core.gateway;

/** Envio de e-mail (SMTP). Sem servidor configurado, {@link #configurado()} é falso e nada é enviado. */
public interface EmailGateway {

    boolean configurado();

    /** Envia uma mensagem HTML. Lança exceção se o servidor recusar ou estiver fora. */
    void enviarHtml(String para, String assunto, String html);
}
