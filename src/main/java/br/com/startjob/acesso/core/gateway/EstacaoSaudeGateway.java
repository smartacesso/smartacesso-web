package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.estacao.BatimentoEstacao;

import java.util.List;

public interface EstacaoSaudeGateway {

    /** Último batimento de cada estação do cliente. */
    List<BatimentoEstacao> listar(Long idCliente);

    /**
     * Grava o batimento na linha da estação (uma por cliente e estação) com o resultado da avaliação.
     *
     * @return true quando a estação acabou de ficar crítica e o alerta ainda não foi mandado: quem chama
     * manda o push. Enquanto continuar crítica, não manda de novo; ao voltar ao normal, o alerta é rearmado.
     */
    boolean gravar(Long idCliente, BatimentoEstacao batimento, boolean critico, String motivoCritico);
}
