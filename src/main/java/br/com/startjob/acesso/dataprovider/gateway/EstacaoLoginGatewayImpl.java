package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.login.EstacaoAutenticada;
import br.com.startjob.acesso.core.gateway.EstacaoLoginGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.ConfiguracaoDesktopEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class EstacaoLoginGatewayImpl implements EstacaoLoginGateway {

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<EstacaoAutenticada> porLoginEUnidade(String login, String unidade) {
        return em.createQuery("""
                        select e from EstacaoEntity e left join fetch e.cliente c left join fetch e.configuracao
                        where (e.removido = false or e.removido is null)
                          and lower(c.nomeUnidadeOrganizacional) = lower(:u) and e.login = :l""", EstacaoEntity.class)
                .setParameter("u", unidade).setParameter("l", login)
                .getResultList().stream().map(EstacaoLoginGatewayImpl::paraDominio).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<EstacaoAutenticada> porId(Long id) {
        return em.createQuery("""
                        select e from EstacaoEntity e left join fetch e.cliente left join fetch e.configuracao
                        where e.id = :id""", EstacaoEntity.class)
                .setParameter("id", id).getResultList().stream().findFirst().map(EstacaoLoginGatewayImpl::paraDominio);
    }

    @Override
    @Transactional
    public void trocarHashSenha(Long id, String hash) {
        EstacaoEntity e = em.find(EstacaoEntity.class, id);
        if (e != null) {
            e.setSenha(hash);
        }
    }

    private static EstacaoAutenticada paraDominio(EstacaoEntity e) {
        ClienteEntity c = e.getCliente();
        ConfiguracaoDesktopEntity cfg = e.getConfiguracao();
        return new EstacaoAutenticada(e.getId(), e.getNome(), e.getStatus(), e.getLogin(), e.getSenha(),
                Boolean.TRUE.equals(e.getRemovido()),
                c == null ? null : c.getId(), c == null ? null : c.getNome(), c == null ? null : c.getEmail(),
                c == null ? null : c.getNomeUnidadeOrganizacional(),
                cfg == null ? null : new EstacaoAutenticada.Configuracao(cfg.getId(), cfg.getBackupDevices(),
                        cfg.getBackupPreferences(), cfg.getPrincipalMode(), cfg.getTopdataUrl(),
                        cfg.getHikivisionBaseUrl(), cfg.getHikivisionUsername(), cfg.getHikivisionPassword()));
    }
}
