package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.gateway.ClienteGateway;
import br.com.startjob.acesso.dataprovider.mapper.ClienteMapper;
import br.com.startjob.acesso.dataprovider.mapper.CycleAvoidingMappingContext;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.Optional;

@RequiredArgsConstructor
@Component
public class ClienteGatewayImpl implements ClienteGateway {

    private final ClienteRepository clienteRepository;
    private final ClienteMapper clienteMapper;

    @Override
    public long countByUnidadeAtiva(String unidade) {
        return clienteRepository.countByUnidadeAtiva(unidade);
    }

    @Override
    public Optional<Cliente> findByUnidadeAtiva(String unidade) {
        return clienteRepository.findByUnidadeAtiva(unidade)
                .map(entity -> clienteMapper.toDomainComPlanos(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    public Optional<Long> idPorUnidade(String unidade) {
        return unidade == null ? Optional.empty()
                : clienteRepository.findByUnidadeAtiva(unidade.trim()).map(ClienteEntity::getId);
    }

    @Override
    public Optional<Cliente> findById(Long id) {
        return id == null ? Optional.empty() : clienteRepository.findById(id)
                .map(entity -> clienteMapper.toDomainResumo(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    public Page<Cliente> buscarClientes(String nome, Pageable pageable) {
        return clienteRepository.buscarClientes(nome, pageable)
                .map(entity -> clienteMapper.toDomainResumo(entity, new CycleAvoidingMappingContext()));
    }

}
