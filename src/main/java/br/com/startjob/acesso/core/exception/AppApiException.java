package br.com.startjob.acesso.core.exception;

import lombok.Getter;

/**
 * Erro da API do app mobile com o status HTTP e o code do legado (AppApiResponses.jsonError), que o app usa
 * para decidir a mensagem.
 */
@Getter
public class AppApiException extends RuntimeException {

    private final int status;
    private final String code;

    public AppApiException(int status, String message, String code) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static AppApiException invalido(String message, String code) {
        return new AppApiException(400, message, code);
    }

    public static AppApiException proibido() {
        return new AppApiException(403, "Perfil não autorizado", "FORBIDDEN");
    }

    public static AppApiException naoEncontrado(String message) {
        return new AppApiException(404, message, "NOT_FOUND");
    }
}
