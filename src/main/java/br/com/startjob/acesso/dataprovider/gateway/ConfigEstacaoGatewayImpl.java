package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.estacao.BackupEstacao;
import br.com.startjob.acesso.core.domain.estacao.ConfigEstacao;
import br.com.startjob.acesso.core.gateway.ConfigEstacaoGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.ConfiguracaoDesktopEntity;
import br.com.startjob.acesso.dataprovider.entity.EquipamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class ConfigEstacaoGatewayImpl implements ConfigEstacaoGateway {

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Optional<ConfigEstacao> buscar(Long idCliente, Long id) {
        Optional<ConfigEstacao> daEstacao = config("EstacaoEntity", idCliente, id);
        return daEstacao.isPresent() ? daEstacao : config("UsuarioEntity", idCliente, id);
    }

    private Optional<ConfigEstacao> config(String entidade, Long idCliente, Long id) {
        List<Object[]> linhas = em.createQuery("select cfg.principalMode, cfg.topdataUrl, cfg.hikivisionBaseUrl, "
                        + "cfg.hikivisionUsername, cfg.hikivisionPassword from " + entidade + " obj "
                        + "left join obj.configuracao cfg where obj.id = :id and obj.cliente.id = :c", Object[].class)
                .setParameter("id", id).setParameter("c", idCliente).getResultList();
        if (linhas.isEmpty()) {
            return Optional.empty();
        }
        Object[] c = linhas.getFirst();
        return Optional.of(new ConfigEstacao((String) c[0], (String) c[1], (String) c[2], (String) c[3], (String) c[4]));
    }

    @Override
    @Transactional
    public Optional<ConfigEstacao> alterar(Long idCliente, Long idEstacao, ConfigEstacao.Alteracao a) {
        List<EstacaoEntity> estacoes = em.createQuery("select e from EstacaoEntity e left join fetch e.configuracao "
                        + "where e.id = :id and e.cliente.id = :c", EstacaoEntity.class)
                .setParameter("id", idEstacao).setParameter("c", idCliente).getResultList();
        if (estacoes.isEmpty()) {
            return Optional.empty();
        }
        EstacaoEntity estacao = estacoes.getFirst();
        ConfiguracaoDesktopEntity cfg = estacao.getConfiguracao();
        if (cfg == null) {
            cfg = new ConfiguracaoDesktopEntity();
            estacao.setConfiguracao(cfg);
        }
        if (a.principalMode() != null) {
            String modo = a.principalMode().trim();
            cfg.setPrincipalMode(modo.isEmpty() ? "auto" : modo);
        }
        if (a.topdataUrl() != null) {
            cfg.setTopdataUrl(a.topdataUrl().trim());
        }
        if (a.hikivisionBaseUrl() != null) {
            cfg.setHikivisionBaseUrl(a.hikivisionBaseUrl().trim());
        }
        if (a.hikivisionUsername() != null) {
            cfg.setHikivisionUsername(a.hikivisionUsername().trim());
        }
        if (a.hikivisionPassword() != null && !a.hikivisionPassword().trim().isEmpty()) {
            cfg.setHikivisionPassword(a.hikivisionPassword().trim());
        }
        cfg.setCliente(estacao.getCliente());
        if (cfg.getId() == null) {
            em.persist(cfg);
        }
        return Optional.of(new ConfigEstacao(cfg.getPrincipalMode(), cfg.getTopdataUrl(), cfg.getHikivisionBaseUrl(),
                cfg.getHikivisionUsername(), cfg.getHikivisionPassword()));
    }

    @Override
    @Transactional
    public Optional<BackupEstacao.Gravado> salvarBackup(Long idCliente, Long id, String preferencias,
                                                        String dispositivos) {
        List<EstacaoEntity> estacoes = em.createQuery("select e from EstacaoEntity e left join fetch e.configuracao "
                        + "where e.id = :id and e.cliente.id = :c", EstacaoEntity.class)
                .setParameter("id", id).setParameter("c", idCliente).getResultList();
        if (!estacoes.isEmpty()) {
            EstacaoEntity estacao = estacoes.getFirst();
            if (estacao.getConfiguracao() == null) {
                estacao.setConfiguracao(new ConfiguracaoDesktopEntity());
            }
            ConfiguracaoDesktopEntity cfg = gravarBackup(estacao.getConfiguracao(), preferencias, dispositivos);
            cfg.setCliente(estacao.getCliente());
            return Optional.of(new BackupEstacao.Gravado(null, cfg.getBackupDevices()));
        }
        List<UsuarioEntity> usuarios = em.createQuery("select u from UsuarioEntity u left join fetch u.configuracao "
                        + "where u.id = :id and u.cliente.id = :c", UsuarioEntity.class)
                .setParameter("id", id).setParameter("c", idCliente).getResultList();
        if (usuarios.isEmpty()) {
            return Optional.empty();
        }
        UsuarioEntity usuario = usuarios.getFirst();
        if (usuario.getConfiguracao() == null) {
            ConfiguracaoDesktopEntity nova = new ConfiguracaoDesktopEntity();
            em.persist(nova);
            usuario.setConfiguracao(nova);
        }
        ConfiguracaoDesktopEntity cfg = gravarBackup(usuario.getConfiguracao(), preferencias, dispositivos);
        return Optional.of(new BackupEstacao.Gravado(usuario.getId(), cfg.getBackupDevices()));
    }

    private ConfiguracaoDesktopEntity gravarBackup(ConfiguracaoDesktopEntity cfg, String preferencias,
                                                   String dispositivos) {
        if (preferencias != null && !preferencias.isEmpty()) {
            cfg.setBackupPreferences(preferencias);
        }
        if (dispositivos != null && !dispositivos.isEmpty()) {
            cfg.setBackupDevices(dispositivos);
        }
        if (cfg.getId() == null) {
            em.persist(cfg);
        }
        return cfg;
    }

    @Override
    @Transactional
    public void sincronizarEquipamentos(Long idCliente, Long idUsuario, List<BackupEstacao.Dispositivo> dispositivos) {
        ClienteEntity cliente = em.getReference(ClienteEntity.class, idCliente);
        UsuarioEntity usuario = em.getReference(UsuarioEntity.class, idUsuario);
        List<EquipamentoEntity> atuais = em.createQuery("select e from EquipamentoEntity e where e.cliente.id = :c "
                        + "and e.usuario.id = :u and (e.removido = false or e.removido is null) order by e.id",
                        EquipamentoEntity.class)
                .setParameter("c", idCliente).setParameter("u", idUsuario).getResultList();
        Set<String> informados = new HashSet<>();
        for (BackupEstacao.Dispositivo d : dispositivos) {
            if (d == null || d.identificador() == null) {
                continue;
            }
            informados.add(d.identificador());
            EquipamentoEntity eq = atuais.stream().filter(e -> Objects.equals(e.getIdentificador(), d.identificador()))
                    .findFirst().orElse(null);
            if (eq == null) {
                eq = new EquipamentoEntity();
                em.persist(eq);
                atuais.add(eq);
            }
            eq.setCliente(cliente);
            eq.setUsuario(usuario);
            eq.setIdentificador(d.identificador());
            eq.setMarca(d.fabricante());
            eq.setNome(d.nome());
            eq.setLocal(d.local());
        }
        for (EquipamentoEntity e : atuais) {
            if (!informados.contains(e.getIdentificador())) {
                e.setRemovido(true);
                e.setDataRemovido(LocalDateTime.now());
            }
        }
    }
}
