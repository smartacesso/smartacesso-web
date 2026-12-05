package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.cliente.ClienteAdmin;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.ClienteAdminGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PlanoEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ClienteAdminGatewayImpl implements ClienteAdminGateway {

    private static final String ATIVO = " and (c.removido = false or c.removido is null)";

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<ClienteAdmin> listar(String busca) {
        boolean filtra = busca != null && !busca.isBlank();
        var q = em.createQuery("select c from ClienteEntity c where 1 = 1" + ATIVO
                + (filtra ? " and (lower(c.nome) like :b or lower(c.nomeUnidadeOrganizacional) like :b)" : "")
                + " order by c.nome, c.id", ClienteEntity.class);
        if (filtra) {
            q.setParameter("b", "%" + busca.trim().toLowerCase() + "%");
        }
        List<ClienteEntity> clientes = q.setMaxResults(500).getResultList();
        Map<Long, Long> pessoas = new HashMap<>();
        for (Object[] r : em.createQuery("select p.cliente.id, count(p) from PedestreEntity p "
                + "where (p.removido = false or p.removido is null) group by p.cliente.id", Object[].class).getResultList()) {
            pessoas.put((Long) r[0], ((Number) r[1]).longValue());
        }
        return clientes.stream().map(c -> paraDominio(c, pessoas.getOrDefault(c.getId(), 0L))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ClienteAdmin> buscar(Long id) {
        return entidade(id).map(c -> paraDominio(c, 0L));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> unidadeDoCliente(Long idCliente) {
        return em.createQuery("select c.nomeUnidadeOrganizacional from ClienteEntity c where c.id = :id", String.class)
                .setParameter("id", idCliente).getResultStream().filter(Objects::nonNull).findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean unidadeEmUso(String unidade, Long excetoId) {
        return em.createQuery("select c.id from ClienteEntity c where lower(c.nomeUnidadeOrganizacional) = :u" + ATIVO,
                        Long.class)
                .setParameter("u", unidade.toLowerCase())
                .getResultStream().anyMatch(id -> !id.equals(excetoId));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean emailEmUso(String email, Long excetoId) {
        return em.createQuery("select c.id from ClienteEntity c where lower(c.email) = :e" + ATIVO, Long.class)
                .setParameter("e", email.toLowerCase())
                .getResultStream().anyMatch(id -> !id.equals(excetoId));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean loginEmUso(Long idCliente, String login) {
        String l = login.toLowerCase();
        return !em.createQuery("select u.id from UsuarioEntity u where u.cliente.id = :c and lower(u.login) = :l "
                        + "and (u.removido = false or u.removido is null)", Long.class)
                .setParameter("c", idCliente).setParameter("l", l).setMaxResults(1).getResultList().isEmpty()
                || !em.createQuery("select e.id from EstacaoEntity e where e.cliente.id = :c and lower(e.login) = :l "
                        + "and (e.removido = false or e.removido is null)", Long.class)
                .setParameter("c", idCliente).setParameter("l", l).setMaxResults(1).getResultList().isEmpty();
    }

    @Override
    @Transactional
    public ClienteAdmin salvar(ClienteAdmin d) {
        ClienteEntity c;
        if (d.id() == null) {
            c = new ClienteEntity();
            c.setRemovido(false);
        } else {
            c = entidade(d.id()).orElseThrow();
        }
        c.setNome(d.nome());
        c.setNomeUnidadeOrganizacional(d.unidade());
        c.setCnpj(d.cnpj());
        c.setEmail(d.email());
        c.setTelefone(d.telefone());
        c.setCelular(d.celular());
        c.setContato(d.contato());
        c.setStatus(d.status() == null ? Status.ATIVO : d.status());
        if (c.getId() == null) {
            em.persist(c);
        }
        Set<Long> mantidos = d.planos().stream().map(ClienteAdmin.Plano::id).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        LocalDateTime agora = LocalDateTime.now();
        for (PlanoEntity existente : planosAtivos(c.getId())) {
            if (!mantidos.contains(existente.getId())) {
                existente.setRemovido(true);
                existente.setDataRemovido(agora);
            }
        }
        for (ClienteAdmin.Plano p : d.planos()) {
            PlanoEntity pe = p.id() == null ? null : em.find(PlanoEntity.class, p.id());
            if (pe == null || pe.getCliente() == null || !c.getId().equals(pe.getCliente().getId())) {
                pe = new PlanoEntity();
                pe.setCliente(c);
                pe.setRemovido(false);
                em.persist(pe);
            }
            pe.setNome(p.nome());
            pe.setStatus(p.status() == null ? Status.ATIVO : p.status());
            pe.setInicio(p.inicio());
            pe.setFim(p.fim());
            pe.setPeriodicidadeCobranca(p.periodicidade());
            pe.setDiaVencimento(p.diaVencimento());
            pe.setValor(p.valor());
        }
        em.flush();
        return paraDominio(c, 0L);
    }

    @Override
    @Transactional
    public void definirAdministrador(Long idCliente, String login, String senhaCifrada) {
        UsuarioEntity u = administrador(idCliente).orElseGet(() -> {
            UsuarioEntity novo = new UsuarioEntity();
            novo.setCliente(em.getReference(ClienteEntity.class, idCliente));
            novo.setPerfil(PerfilAcesso.ADMINISTRADOR);
            novo.setStatus(Status.ATIVO);
            novo.setRemovido(false);
            return novo;
        });
        u.setLogin(login);
        if (u.getNome() == null || u.getNome().isBlank()) {
            u.setNome(login);
        }
        u.setSenha(senhaCifrada);
        if (u.getId() == null) {
            em.persist(u);
        }
    }

    @Override
    @Transactional
    public void excluir(Long id) {
        ClienteEntity c = entidade(id).orElseThrow();
        c.setRemovido(true);
        c.setDataRemovido(LocalDateTime.now());
    }

    private Optional<UsuarioEntity> administrador(Long idCliente) {
        return em.createQuery("select u from UsuarioEntity u where u.cliente.id = :c and u.perfil = :p "
                        + "and (u.removido = false or u.removido is null) order by u.id", UsuarioEntity.class)
                .setParameter("c", idCliente).setParameter("p", PerfilAcesso.ADMINISTRADOR)
                .setMaxResults(1).getResultStream().findFirst();
    }

    private List<PlanoEntity> planosAtivos(Long idCliente) {
        return em.createQuery("select p from PlanoEntity p where p.cliente.id = :c "
                        + "and (p.removido = false or p.removido is null) order by p.id", PlanoEntity.class)
                .setParameter("c", idCliente).getResultList();
    }

    private Optional<ClienteEntity> entidade(Long id) {
        return em.createQuery("select c from ClienteEntity c where c.id = :id" + ATIVO, ClienteEntity.class)
                .setParameter("id", id).getResultStream().findFirst();
    }

    private ClienteAdmin paraDominio(ClienteEntity c, long pessoas) {
        List<ClienteAdmin.Plano> planos = planosAtivos(c.getId()).stream()
                .map(p -> new ClienteAdmin.Plano(p.getId(), p.getNome(), p.getStatus(), p.getInicio(), p.getFim(),
                        p.getPeriodicidadeCobranca(), p.getDiaVencimento(), p.getValor()))
                .toList();
        return new ClienteAdmin(c.getId(), c.getNome(), c.getNomeUnidadeOrganizacional(), c.getCnpj(), c.getEmail(),
                c.getTelefone(), c.getCelular(), c.getContato(), c.getStatus(), planos,
                administrador(c.getId()).map(UsuarioEntity::getLogin).orElse(null), pessoas);
    }
}
