package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.relatorio.RelatorioVisitantes.Visitante;

import java.util.Collection;
import java.util.List;

public interface RelatorioVisitantesGateway {

    /** Visitantes do cliente pelos ids, com a empresa visitada e quem cadastrou. */
    List<Visitante> visitantes(Long idCliente, Collection<Long> ids);
}
