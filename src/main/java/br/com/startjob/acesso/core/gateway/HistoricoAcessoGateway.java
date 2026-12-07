package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.acesso.AcessoHistorico;

import java.time.LocalDateTime;
import java.util.List;

public interface HistoricoAcessoGateway {

    /**
     * Acessos do cliente entre {@code de} e {@code ate} (inclusive), não removidos e sem os INDEFINIDO, do mais
     * recente para o mais antigo, pulando {@code offset} e trazendo até {@code limite}.
     */
    List<AcessoHistorico> periodo(Long idCliente, LocalDateTime de, LocalDateTime ate, int offset, int limite);
}
