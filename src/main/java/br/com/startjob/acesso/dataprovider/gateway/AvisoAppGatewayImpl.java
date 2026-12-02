package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.gateway.AvisoAppGateway;
import br.com.startjob.acesso.dataprovider.entity.AvisoAppEntity;
import br.com.startjob.acesso.dataprovider.mapper.AvisoAppMapper;
import br.com.startjob.acesso.dataprovider.mapper.CycleAvoidingMappingContext;
import br.com.startjob.acesso.dataprovider.repository.AvisoAppRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@RequiredArgsConstructor
@Component
public class AvisoAppGatewayImpl implements AvisoAppGateway {

    private final AvisoAppRepository avisoAppRepository;
    private final ClienteRepository clienteRepository;
    private final AvisoAppMapper avisoAppMapper;

    @Override
    @Transactional(readOnly = true)
    public Optional<AvisoApp> findById(Long id) {
        return avisoAppRepository.findByIdComplete(id)
                .map(entity -> avisoAppMapper.toDomain(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    @Transactional
    public AvisoApp save(AvisoApp avisoApp) {
        if (avisoApp.getId() != null) {
            Optional<AvisoAppEntity> existingOpt = avisoAppRepository.findByIdComplete(avisoApp.getId());
            if (existingOpt.isPresent()) {
                AvisoAppEntity existing = existingOpt.get();
                existing.setRemovido(avisoApp.getRemovido() != null ? avisoApp.getRemovido() : false);
                existing.setDataRemovido(avisoApp.getDataRemovido());
                existing.setTitulo(avisoApp.getTitulo());
                existing.setDescricao(avisoApp.getDescricao());
                existing.setDataPublicacao(avisoApp.getDataPublicacao());
                existing.setImagem(avisoApp.getImagem());

                AvisoAppEntity saved = avisoAppRepository.save(existing);
                return avisoAppMapper.toDomain(saved, new CycleAvoidingMappingContext());
            }
        }

        AvisoAppEntity entity = avisoAppMapper.toEntity(avisoApp, new CycleAvoidingMappingContext());
        if (avisoApp.getCliente() != null && avisoApp.getCliente().getId() != null) {
            entity.setCliente(clienteRepository.getReferenceById(avisoApp.getCliente().getId()));
        }
        if (entity.getRemovido() == null) {
            entity.setRemovido(false);
        }

        AvisoAppEntity saved = avisoAppRepository.save(entity);
        return avisoAppMapper.toDomain(saved, new CycleAvoidingMappingContext());
    }
}
