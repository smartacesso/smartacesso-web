package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;

import java.util.Optional;

public interface CadastroExternoGateway {

    CadastroExterno save(CadastroExterno cadastroExterno);

    Optional<CadastroExterno> findById(Long id);

    long countTotemPendentesByCliente(Long idCliente);
}
