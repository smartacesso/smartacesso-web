package br.com.startjob.acesso.core.domain.estacao;

import java.time.LocalDateTime;
import java.util.List;

/** Todas as estações do cliente, da mais urgente para a saudável. */
public record ResumoSaude(
        LocalDateTime agora,
        List<SaudeEstacao> estacoes,
        long criticas,
        long semSinal,
        long atencao,
        long ok,
        long catracas,
        long catracasDesconectadas
) {
}
