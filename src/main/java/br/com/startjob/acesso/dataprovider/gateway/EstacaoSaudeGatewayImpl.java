package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.estacao.BatimentoEstacao;
import br.com.startjob.acesso.core.gateway.EstacaoSaudeGateway;
import br.com.startjob.acesso.dataprovider.repository.EstacaoSaudeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EstacaoSaudeGatewayImpl implements EstacaoSaudeGateway {

    private final EstacaoSaudeRepository repository;

    @Override
    public List<BatimentoEstacao> listar(Long idCliente) {
        return repository.listarDoCliente(idCliente);
    }
}
