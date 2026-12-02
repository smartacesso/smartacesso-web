package br.com.startjob.acesso.core.domain.notificacao;

public record FirebaseStatus(
        boolean pathConfigured,
        boolean fileExists,
        boolean ready
) {
}
