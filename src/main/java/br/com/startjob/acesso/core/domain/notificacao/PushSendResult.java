package br.com.startjob.acesso.core.domain.notificacao;

public record PushSendResult(
        boolean success,
        String messageId,
        String error,
        boolean tokenInvalid
) {

    public static PushSendResult ok(String messageId) {
        return new PushSendResult(true, messageId, null, false);
    }

    public static PushSendResult failure(String error, boolean tokenInvalid) {
        return new PushSendResult(false, null, error, tokenInvalid);
    }
}
