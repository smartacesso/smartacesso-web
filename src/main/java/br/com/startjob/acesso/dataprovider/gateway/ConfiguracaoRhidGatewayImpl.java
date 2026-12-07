package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.rhid.ConfiguracaoRhidResumo;
import br.com.startjob.acesso.core.domain.rhid.SalvarConfiguracaoRhid;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.ConfiguracaoRhidGateway;
import br.com.startjob.acesso.dataprovider.entity.ConfiguracaoRhidEntity;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.ConfiguracaoRhidRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@RequiredArgsConstructor
@Component
public class ConfiguracaoRhidGatewayImpl implements ConfiguracaoRhidGateway {

    private final ConfiguracaoRhidRepository repository;
    private final ClienteRepository clienteRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ConfiguracaoRhidResumo> listar(Long idCliente) {
        return repository.doCliente(idCliente).stream().map(ConfiguracaoRhidGatewayImpl::resumo).toList();
    }

    @Override
    @Transactional
    public ConfiguracaoRhidResumo salvar(Long idCliente, SalvarConfiguracaoRhid d) {
        ConfiguracaoRhidEntity c;
        if (d.id() == null) {
            c = new ConfiguracaoRhidEntity();
            c.setCliente(clienteRepository.getReferenceById(idCliente));
        } else {
            c = repository.doCliente(idCliente, d.id())
                    .orElseThrow(() -> new BusinessException("Configuração RHID não encontrada."));
        }
        c.setEmail(d.email().trim());
        c.setDominio(d.dominio());
        c.setUrlBase(d.urlBase());
        c.setIntervaloMinutos(d.intervaloMinutos());
        c.setExportacaoAutomatica(Boolean.TRUE.equals(d.exportacaoAutomatica()));
        if (d.senha() != null && !d.senha().isBlank()) {
            c.setSenha(d.senha());
        }
        return resumo(repository.save(c));
    }

    private static ConfiguracaoRhidResumo resumo(ConfiguracaoRhidEntity c) {
        return new ConfiguracaoRhidResumo(c.getId(), c.getEmail(), c.getDominio(), c.getUrlBase(),
                c.getIntervaloMinutos(), Boolean.TRUE.equals(c.getExportacaoAutomatica()));
    }
}
