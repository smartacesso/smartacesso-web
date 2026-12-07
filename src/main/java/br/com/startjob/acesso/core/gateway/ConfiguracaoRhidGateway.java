package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.rhid.ConfiguracaoRhidResumo;
import br.com.startjob.acesso.core.domain.rhid.SalvarConfiguracaoRhid;

import java.util.List;

public interface ConfiguracaoRhidGateway {

    List<ConfiguracaoRhidResumo> listar(Long idCliente);

    /** Cria ou altera; uma configuração de outro cliente não é encontrada (BusinessException). */
    ConfiguracaoRhidResumo salvar(Long idCliente, SalvarConfiguracaoRhid dados);
}
