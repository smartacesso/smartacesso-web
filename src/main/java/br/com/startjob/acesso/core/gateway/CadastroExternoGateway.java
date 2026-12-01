package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

public interface CadastroExternoGateway {

    CadastroExterno save(CadastroExterno cadastroExterno);

    Optional<CadastroExterno> findById(Long id);

    long countTotemPendentesByCliente(Long idCliente);

    Page<CadastroExterno> findTotemPendentesByCliente(Long idCliente, Pageable pageable);

    Optional<CadastroExterno> findTotemByIdAndCliente(Long id, Long idCliente);

    Optional<CadastroExterno> findTotemPendenteByClienteAndToken(Long idCliente, Long token);
}
