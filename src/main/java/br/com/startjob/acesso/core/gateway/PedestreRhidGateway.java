package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.rhid.FuncionarioExterno;

/**
 * Pedestre do cliente gravado a partir do funcionário da fonte externa (opção "persistir pedestres" da
 * integração RHID), como persistirOuAtualizarPedestre do legado: acha por CPF, depois por matrícula; cria
 * empresa (por CNPJ), departamento e cargo quando faltam.
 */
public interface PedestreRhidGateway {

    boolean existe(Long idCliente, FuncionarioExterno funcionario);

    /** @return true se criou, false se atualizou */
    boolean gravar(Long idCliente, FuncionarioExterno funcionario);
}
