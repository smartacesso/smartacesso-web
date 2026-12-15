package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.estacao.EstacaoCadastro;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.EstacaoCadastroGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.ConfiguracaoDesktopEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoEntity;
import jakarta.persistence.EntityManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class EstacaoCadastroGatewayImpl implements EstacaoCadastroGateway {

    private static final String ATIVA = " and (e.removido = false or e.removido is null)";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final EntityManager em;

    private record Batimento(LocalDateTime quando, String versao) {
    }

    @Override
    @Transactional(readOnly = true)
    public List<EstacaoCadastro> listar(Long idCliente, String busca) {
        boolean filtra = busca != null && !busca.isBlank();
        var q = em.createQuery("select e from EstacaoEntity e left join fetch e.configuracao where e.cliente.id = :cliente"
                + ATIVA + (filtra ? " and (lower(e.nome) like :b or lower(e.login) like :b)" : "")
                + " order by e.nome, e.id", EstacaoEntity.class).setParameter("cliente", idCliente);
        if (filtra) {
            q.setParameter("b", "%" + busca.trim().toLowerCase() + "%");
        }
        Long principal = principal(idCliente);
        Map<Long, Batimento> batimentos = new HashMap<>();
        for (Object[] r : em.createQuery("select s.idEstacao, s.dataBatimento, s.versaoCore from EstacaoSaudeEntity s "
                + "where s.cliente.id = :cliente and (s.removido = false or s.removido is null)", Object[].class)
                .setParameter("cliente", idCliente).getResultList()) {
            batimentos.put((Long) r[0], new Batimento((LocalDateTime) r[1], (String) r[2]));
        }
        return q.getResultList().stream()
                .map(e -> paraDominio(e, principal, batimentos.get(e.getId())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<EstacaoCadastro> buscar(Long idCliente, Long id) {
        Long principal = principal(idCliente);
        return entidade(idCliente, id).map(e -> paraDominio(e, principal, null));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean loginEmUso(Long idCliente, String login, Long excetoId) {
        String l = login.toLowerCase();
        boolean outraEstacao = em.createQuery("select e.id from EstacaoEntity e where e.cliente.id = :cliente "
                        + "and lower(e.login) = :login" + ATIVA, Long.class)
                .setParameter("cliente", idCliente).setParameter("login", l)
                .getResultStream().anyMatch(id -> !id.equals(excetoId));
        boolean usuario = !em.createQuery("select u.id from UsuarioEntity u where u.cliente.id = :cliente "
                        + "and lower(u.login) = :login and (u.removido = false or u.removido is null)", Long.class)
                .setParameter("cliente", idCliente).setParameter("login", l)
                .setMaxResults(1).getResultList().isEmpty();
        return outraEstacao || usuario;
    }

    @Override
    @Transactional
    public EstacaoCadastro salvar(Long idCliente, EstacaoCadastro d, String senhaCifrada, String senhaHikivision) {
        EstacaoEntity e;
        if (d.id() == null) {
            e = new EstacaoEntity();
            e.setCliente(em.getReference(ClienteEntity.class, idCliente));
            e.setRemovido(false);
        } else {
            e = entidade(idCliente, d.id()).orElseThrow();
        }
        e.setNome(d.nome());
        e.setLogin(d.login());
        e.setStatus(d.status() == null ? Status.ATIVO : d.status());
        if (senhaCifrada != null) {
            e.setSenha(senhaCifrada);
        }
        ConfiguracaoDesktopEntity c = e.getConfiguracao();
        if (c == null) {
            c = new ConfiguracaoDesktopEntity();
            c.setCliente(em.getReference(ClienteEntity.class, idCliente));
            c.setRemovido(false);
            e.setConfiguracao(c);
        }
        c.setPrincipalMode(d.principalMode() == null || d.principalMode().isBlank() ? "auto" : d.principalMode());
        c.setTopdataUrl(d.topdataUrl());
        c.setHikivisionBaseUrl(d.hikivisionBaseUrl());
        c.setHikivisionUsername(d.hikivisionUsername());
        if (senhaHikivision != null) {
            c.setHikivisionPassword(senhaHikivision);
        }
        if (e.getId() == null) {
            em.persist(e);
        }
        em.flush();
        ClienteEntity cliente = em.find(ClienteEntity.class, idCliente);
        Long atual = cliente.getIdEstacaoPrincipal();
        if (d.principalDaUnidade()) {
            cliente.setIdEstacaoPrincipal(e.getId());
        } else if (e.getId().equals(atual)) {
            cliente.setIdEstacaoPrincipal(null);
        }
        return paraDominio(e, cliente.getIdEstacaoPrincipal(), null);
    }

    @Override
    @Transactional
    public void excluir(Long idCliente, Long id) {
        EstacaoEntity e = entidade(idCliente, id).orElseThrow();
        e.setRemovido(true);
        e.setDataRemovido(LocalDateTime.now());
        ClienteEntity cliente = em.find(ClienteEntity.class, idCliente);
        if (id.equals(cliente.getIdEstacaoPrincipal())) {
            cliente.setIdEstacaoPrincipal(null);
        }
    }

    private Long principal(Long idCliente) {
        return em.createQuery("select c.idEstacaoPrincipal from ClienteEntity c where c.id = :id", Long.class)
                .setParameter("id", idCliente).getResultStream().filter(Objects::nonNull).findFirst().orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BackupEquipamentos> backupEquipamentos(Long idCliente, Long id) {
        return entidade(idCliente, id).map(e -> {
            ConfiguracaoDesktopEntity c = e.getConfiguracao();
            return new BackupEquipamentos(e.getNome(), c == null ? null : c.getBackupDevices(),
                    c == null ? null : c.getDataAlteracao());
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> nomesDeEquipamento(Long idCliente) {
        List<String> backups = em.createQuery("select c.backupDevices from EstacaoEntity e join e.configuracao c "
                        + "where e.cliente.id = :cliente and c.backupDevices is not null" + ATIVA
                        + " order by c.dataAlteracao asc", String.class)
                .setParameter("cliente", idCliente).getResultList();
        Map<String, String> nomes = new HashMap<>();
        for (String json : backups) {
            try {
                for (JsonNode eq : JSON.readTree(json)) {
                    String codigo = texto(eq, "identifier");
                    if (codigo == null) {
                        continue;
                    }
                    String nome = texto(eq, "name");
                    nomes.put(codigo, nome != null ? nome : codigo);
                }
            } catch (RuntimeException ex) {
                // backup que não é a lista esperada: ignora, o relatório mostra o código
            }
        }
        return nomes;
    }

    private static String texto(JsonNode no, String campo) {
        JsonNode v = no.get(campo);
        if (v == null || v.isNull()) {
            return null;
        }
        String s = v.asString().trim();
        return s.isEmpty() ? null : s;
    }

    private Optional<EstacaoEntity> entidade(Long idCliente, Long id) {
        return em.createQuery("select e from EstacaoEntity e left join fetch e.configuracao "
                        + "where e.id = :id and e.cliente.id = :cliente" + ATIVA, EstacaoEntity.class)
                .setParameter("id", id).setParameter("cliente", idCliente)
                .getResultStream().findFirst();
    }

    private static EstacaoCadastro paraDominio(EstacaoEntity e, Long principal, Batimento b) {
        ConfiguracaoDesktopEntity c = e.getConfiguracao();
        return new EstacaoCadastro(e.getId(), e.getNome(), e.getLogin(), e.getStatus(), e.getId().equals(principal),
                c == null || c.getPrincipalMode() == null ? "auto" : c.getPrincipalMode(),
                c == null ? null : c.getTopdataUrl(),
                c == null ? null : c.getHikivisionBaseUrl(),
                c == null ? null : c.getHikivisionUsername(),
                c != null && c.getHikivisionPassword() != null && !c.getHikivisionPassword().isBlank(),
                b == null ? null : b.quando(), b == null ? null : b.versao());
    }
}
