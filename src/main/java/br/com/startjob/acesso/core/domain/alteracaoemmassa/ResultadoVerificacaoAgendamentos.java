package br.com.startjob.acesso.core.domain.alteracaoemmassa;

import java.util.Set;

public record ResultadoVerificacaoAgendamentos(
        int ativados,
        int expirados,
        Set<Long> clientesNotificados
) {
}
