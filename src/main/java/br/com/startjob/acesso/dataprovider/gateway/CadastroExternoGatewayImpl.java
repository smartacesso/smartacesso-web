package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.mapper.CadastroExternoMapper;
import br.com.startjob.acesso.dataprovider.mapper.CycleAvoidingMappingContext;
import br.com.startjob.acesso.dataprovider.repository.CadastroExternoRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@RequiredArgsConstructor
@Component
public class CadastroExternoGatewayImpl implements CadastroExternoGateway {

    private final CadastroExternoRepository cadastroExternoRepository;
    private final ClienteRepository clienteRepository;
    private final EmpresaRepository empresaRepository;
    private final PedestreRepository pedestreRepository;
    private final CadastroExternoMapper cadastroExternoMapper;

    @Override
    @Transactional
    public CadastroExterno save(CadastroExterno cadastroExterno) {
        if (cadastroExterno.getId() != null) {
            Optional<CadastroExternoEntity> existingOpt = cadastroExternoRepository.findByIdComplete(cadastroExterno.getId());
            if (existingOpt.isPresent()) {
                CadastroExternoEntity existing = existingOpt.get();
                existing.setRemovido(cadastroExterno.getRemovido() != null ? cadastroExterno.getRemovido() : false);
                existing.setDataRemovido(cadastroExterno.getDataRemovido());
                existing.setTipo(cadastroExterno.getTipo());
                existing.setToken(cadastroExterno.getToken());
                existing.setStatusCadastroExterno(cadastroExterno.getStatusCadastroExterno());
                existing.setDataCadastroDaFace(cadastroExterno.getDataCadastroDaFace());
                existing.setCodigoResultadoProcessamento(cadastroExterno.getCodigoResultadoProcessamento());
                existing.setDescricaoResultadoProcessamento(cadastroExterno.getDescricaoResultadoProcessamento());
                existing.setPrimeiraFoto(cadastroExterno.getPrimeiraFoto());
                existing.setSegundaFoto(cadastroExterno.getSegundaFoto());
                existing.setTerceiraFoto(cadastroExterno.getTerceiraFoto());
                existing.setImageWidth(cadastroExterno.getImageWidth());
                existing.setImageHeight(cadastroExterno.getImageHeight());
                existing.setCpfVisitante(cadastroExterno.getCpfVisitante());
                existing.setNomeVisitante(cadastroExterno.getNomeVisitante());
                existing.setObservacaoTotem(cadastroExterno.getObservacaoTotem());
                existing.setMotivoRecusa(cadastroExterno.getMotivoRecusa());
                existing.setDataDecisao(cadastroExterno.getDataDecisao());
                existing.setEmailApp(cadastroExterno.getEmailApp());
                existing.setLoginApp(cadastroExterno.getLoginApp());
                existing.setSenhaApp(cadastroExterno.getSenhaApp());

                vincularReferencias(existing, cadastroExterno);

                CadastroExternoEntity saved = cadastroExternoRepository.save(existing);
                return enriquecerRetorno(saved, cadastroExterno);
            }
        }

        CadastroExternoEntity entity = cadastroExternoMapper.toEntity(cadastroExterno, new CycleAvoidingMappingContext());
        vincularReferencias(entity, cadastroExterno);
        if (entity.getRemovido() == null) {
            entity.setRemovido(false);
        }

        CadastroExternoEntity saved = cadastroExternoRepository.save(entity);
        return enriquecerRetorno(saved, cadastroExterno);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CadastroExterno> findById(Long id) {
        return cadastroExternoRepository.findByIdComplete(id)
                .map(entity -> cadastroExternoMapper.toDomain(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    @Transactional(readOnly = true)
    public long countTotemPendentesByCliente(Long idCliente) {
        return cadastroExternoRepository.countByClienteAndTipoAndStatus(
                idCliente,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CadastroExterno> findTotemPendentesByCliente(Long idCliente, Pageable pageable) {
        Sort defaultSort = Sort.by(Sort.Order.desc("dataCriacao"), Sort.Order.desc("id"));
        Pageable effectivePageable;
        if (pageable == null || pageable.isUnpaged()) {
            effectivePageable = PageRequest.of(0, 15, defaultSort);
        } else if (pageable.getSort().isUnsorted()) {
            effectivePageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), defaultSort);
        } else {
            effectivePageable = pageable;
        }

        return cadastroExternoRepository.findByClienteAndTipoAndStatus(
                        idCliente,
                        TipoCadastroExterno.TOTEM_VISITANTE,
                        StatusCadastroExterno.AGUARDANDO_APROVACAO,
                        effectivePageable
                )
                .map(entity -> cadastroExternoMapper.toDomain(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CadastroExterno> findTotemByIdAndCliente(Long id, Long idCliente) {
        return cadastroExternoRepository.findByIdAndClienteAndTipo(
                        id,
                        idCliente,
                        TipoCadastroExterno.TOTEM_VISITANTE
                )
                .map(entity -> cadastroExternoMapper.toDomain(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CadastroExterno> findLinkConviteAtivo(Long idCliente, Long token) {
        return cadastroExternoRepository.findByClienteAndTipoAndTokenAndStatus(idCliente,
                        TipoCadastroExterno.FACIAL_LINK_CONVITE, token, StatusCadastroExterno.AGUARDANDO_CADASTRO)
                .stream().findFirst()
                .map(entity -> cadastroExternoMapper.toDomain(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CadastroExterno> findLinkPrecadastroAtivo(Long idCliente, Long idPedestre, Long token) {
        return cadastroExternoRepository.findByClienteAndTipoAndTokenAndStatus(idCliente,
                        TipoCadastroExterno.FACIAL_LINK_PRECADASTRO, token, StatusCadastroExterno.AGUARDANDO_CADASTRO)
                .stream()
                .filter(c -> c.getPedestre() != null && idPedestre.equals(c.getPedestre().getId()))
                .findFirst()
                .map(entity -> cadastroExternoMapper.toDomain(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CadastroExterno> findTotemPendenteByClienteAndToken(Long idCliente, Long token) {
        return cadastroExternoRepository.findByClienteAndTipoAndTokenAndStatus(
                        idCliente,
                        TipoCadastroExterno.TOTEM_VISITANTE,
                        token,
                        StatusCadastroExterno.AGUARDANDO_APROVACAO
                ).stream()
                .findFirst()
                .map(entity -> cadastroExternoMapper.toDomain(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    @Transactional(readOnly = true)
    public long countPendentesByClienteAndTipo(Long idCliente, TipoCadastroExterno tipo) {
        return cadastroExternoRepository.countByClienteAndTipoAndStatus(idCliente, tipo,
                StatusCadastroExterno.AGUARDANDO_APROVACAO);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CadastroExterno> findPendentesByClienteAndTipo(Long idCliente, TipoCadastroExterno tipo, Pageable pageable) {
        Sort ordem = Sort.by(Sort.Order.asc("dataCriacao"), Sort.Order.asc("id"));
        Pageable p = pageable == null || pageable.isUnpaged() ? PageRequest.of(0, 50, ordem)
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), ordem);
        return cadastroExternoRepository.findByClienteAndTipoAndStatus(idCliente, tipo,
                        StatusCadastroExterno.AGUARDANDO_APROVACAO, p)
                .map(entity -> cadastroExternoMapper.toDomain(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CadastroExterno> findByIdAndClienteAndTipo(Long id, Long idCliente, TipoCadastroExterno tipo) {
        return cadastroExternoRepository.findByIdAndClienteAndTipo(id, idCliente, tipo)
                .map(entity -> cadastroExternoMapper.toDomain(entity, new CycleAvoidingMappingContext()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findClientesComErrosInternos() {
        return cadastroExternoRepository.findClientesComErrosInternos(StatusCadastroExterno.ERRO,
                List.of(TipoCadastroExterno.CADASTRO_INTERNO_COMPLETO, TipoCadastroExterno.CADASTRO_INTERNO_SIMPLIFICADO));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CadastroExterno> findErrosInternosByCliente(Long idCliente) {
        return cadastroExternoRepository.findErrosInternos(idCliente, StatusCadastroExterno.ERRO,
                        List.of(TipoCadastroExterno.CADASTRO_INTERNO_COMPLETO, TipoCadastroExterno.CADASTRO_INTERNO_SIMPLIFICADO))
                .stream()
                .map(entity -> cadastroExternoMapper.toDomain(entity, new CycleAvoidingMappingContext()))
                .toList();
    }

    private void vincularReferencias(CadastroExternoEntity target, CadastroExterno source) {
        if (source.getCliente() != null && source.getCliente().getId() != null) {
            target.setCliente(clienteRepository.getReferenceById(source.getCliente().getId()));
        } else {
            target.setCliente(null);
        }

        if (source.getEmpresa() != null && source.getEmpresa().getId() != null) {
            target.setEmpresa(empresaRepository.getReferenceById(source.getEmpresa().getId()));
        } else {
            target.setEmpresa(null);
        }

        if (source.getPedestre() != null && source.getPedestre().getId() != null) {
            target.setPedestre(pedestreRepository.getReferenceById(source.getPedestre().getId()));
        } else {
            target.setPedestre(null);
        }

        if (source.getPedestreGerador() != null && source.getPedestreGerador().getId() != null) {
            target.setPedestreGerador(pedestreRepository.getReferenceById(source.getPedestreGerador().getId()));
        } else {
            target.setPedestreGerador(null);
        }
    }

    private CadastroExterno enriquecerRetorno(CadastroExternoEntity saved, CadastroExterno original) {
        CadastroExterno domain = cadastroExternoMapper.toDomain(saved, new CycleAvoidingMappingContext());
        if (domain != null) {
            if (original.getCliente() != null) {
                domain.setCliente(original.getCliente());
            }
            if (original.getEmpresa() != null) {
                domain.setEmpresa(original.getEmpresa());
            }
            if (original.getPedestre() != null) {
                domain.setPedestre(original.getPedestre());
            }
            if (original.getPedestreGerador() != null) {
                domain.setPedestreGerador(original.getPedestreGerador());
            }
        }
        return domain;
    }
}
