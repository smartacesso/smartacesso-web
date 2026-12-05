package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.local.Local;
import br.com.startjob.acesso.core.gateway.LocalGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.LocalEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class LocalGatewayImpl implements LocalGateway {

    private static final String ATIVO = " and (l.removido = false or l.removido is null)";

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<Local> listar(Long idCliente, String nome) {
        boolean filtra = nome != null && !nome.isBlank();
        var q = em.createQuery("select distinct l from LocalEntity l left join fetch l.hikivisionDeviceNames "
                + "where l.cliente.id = :cliente" + ATIVO + (filtra ? " and lower(l.nome) like :nome" : "")
                + " order by l.nome, l.id", LocalEntity.class).setParameter("cliente", idCliente);
        if (filtra) {
            q.setParameter("nome", "%" + nome.trim().toLowerCase() + "%");
        }
        List<LocalEntity> locais = q.getResultList();
        Map<String, Long> pessoas = new HashMap<>();
        for (Object[] r : em.createQuery("select p.uuidLocal, count(p) from PedestreEntity p where p.cliente.id = :cliente "
                        + "and p.uuidLocal is not null and (p.removido = false or p.removido is null) group by p.uuidLocal",
                Object[].class).setParameter("cliente", idCliente).getResultList()) {
            pessoas.put((String) r[0], ((Number) r[1]).longValue());
        }
        return locais.stream().map(l -> paraDominio(l, pessoas.getOrDefault(l.getUuid(), 0L))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Local> buscar(Long idCliente, Long id) {
        return entidade(idCliente, id).map(l -> paraDominio(l, 0L));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existeNome(Long idCliente, String nome, Long excetoId) {
        return !em.createQuery("select l.id from LocalEntity l where l.cliente.id = :cliente and lower(l.nome) = :nome"
                        + ATIVO, Long.class)
                .setParameter("cliente", idCliente)
                .setParameter("nome", nome.trim().toLowerCase())
                .getResultStream()
                .filter(id -> excetoId == null || !id.equals(excetoId))
                .toList().isEmpty();
    }

    @Override
    @Transactional
    public Local salvar(Long idCliente, Long id, String nome, List<String> cameras) {
        LocalEntity l = id == null ? novo(idCliente) : entidade(idCliente, id).orElseThrow();
        l.setNome(nome);
        if (l.getUuid() == null || l.getUuid().isBlank()) {
            l.setUuid(UUID.randomUUID().toString());
        }
        l.getHikivisionDeviceNames().clear();
        l.getHikivisionDeviceNames().addAll(cameras);
        l.setDataAlteracao(LocalDateTime.now());
        if (l.getId() == null) {
            em.persist(l);
        }
        em.flush();
        return paraDominio(l, 0L);
    }

    @Override
    @Transactional
    public void excluir(Long idCliente, Long id) {
        LocalEntity l = entidade(idCliente, id).orElseThrow();
        l.setRemovido(true);
        l.setDataRemovido(LocalDateTime.now());
        l.setDataAlteracao(LocalDateTime.now());
    }

    private LocalEntity novo(Long idCliente) {
        LocalEntity l = new LocalEntity();
        l.setCliente(em.getReference(ClienteEntity.class, idCliente));
        l.setRemovido(false);
        return l;
    }

    private Optional<LocalEntity> entidade(Long idCliente, Long id) {
        return em.createQuery("select l from LocalEntity l left join fetch l.hikivisionDeviceNames "
                        + "where l.id = :id and l.cliente.id = :cliente" + ATIVO, LocalEntity.class)
                .setParameter("id", id)
                .setParameter("cliente", idCliente)
                .getResultStream().findFirst();
    }

    private static Local paraDominio(LocalEntity l, long pessoas) {
        return new Local(l.getId(), l.getNome(), l.getUuid(), new ArrayList<>(l.getHikivisionDeviceNames()), pessoas);
    }
}
