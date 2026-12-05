package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.estacao.BatimentoEstacao;

import java.util.List;

public interface EstacaoSaudeGateway {

    /** Último batimento de cada estação do cliente. */
    List<BatimentoEstacao> listar(Long idCliente);
}
