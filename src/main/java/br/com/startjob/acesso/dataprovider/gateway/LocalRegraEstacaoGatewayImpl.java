package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.gateway.LocalRegraEstacaoGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.LocalEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class LocalRegraEstacaoGatewayImpl implements LocalRegraEstacaoGateway {

    private final EntityManager em;

    @Override
    @Transactional
    public void gravarLocal(Long idCliente, String uuid, String nome, Boolean removido, List<String> cameras) {
        LocalEntity local = primeiro(em.createQuery("select l from LocalEntity l where l.uuid = :u and l.cliente.id = :c "
                        + "order by l.id", LocalEntity.class)
                .setParameter("u", uuid).setParameter("c", idCliente).setMaxResults(1).getResultList());
        if (local == null) {
            local = primeiro(em.createQuery("select l from LocalEntity l where l.nome = :n and l.cliente.id = :c "
                            + "and (l.uuid is null or l.uuid = '') order by l.id", LocalEntity.class)
                    .setParameter("n", nome).setParameter("c", idCliente).setMaxResults(1).getResultList());
        }
        boolean novo = local == null;
        if (novo) {
            local = new LocalEntity();
            local.setCliente(em.getReference(ClienteEntity.class, idCliente));
        }
        local.setUuid(uuid);
        local.setNome(nome);
        if (removido != null) {
            local.setRemovido(removido);
            local.setDataRemovido(removido ? LocalDateTime.now() : null);
        }
        if (cameras != null) {
            local.getHikivisionDeviceNames().clear();
            local.getHikivisionDeviceNames().addAll(new ArrayList<>(cameras));
        }
        if (novo) {
            em.persist(local);
        }
    }

    @Override
    @Transactional
    public void atualizarRegra(Long idCliente, Long id, String uniqueId, Integer idPlano, Integer idTemplate) {
        UUID u = uuid(uniqueId);
        RegraEntity regra = null;
        if (u != null) {
            regra = primeiro(em.createQuery("select r from RegraEntity r where r.uniqueId = :u and r.cliente.id = :c "
                            + "order by r.id", RegraEntity.class)
                    .setParameter("u", u).setParameter("c", idCliente).setMaxResults(1).getResultList());
        }
        if (regra == null && id != null) {
            regra = primeiro(em.createQuery("select r from RegraEntity r where r.id = :id and r.cliente.id = :c",
                            RegraEntity.class)
                    .setParameter("id", id).setParameter("c", idCliente).getResultList());
        }
        if (regra == null) {
            return;
        }
        if (idPlano != null) {
            regra.setIdPlano(idPlano);
        }
        if (idTemplate != null) {
            regra.setIdTemplate(idTemplate);
        }
        if (regra.getUniqueId() == null && u != null) {
            regra.setUniqueId(u);
        }
    }

    private static <T> T primeiro(List<T> lista) {
        return lista.isEmpty() ? null : lista.getFirst();
    }

    private static UUID uuid(String valor) {
        if (valor == null || valor.isBlank() || "null".equalsIgnoreCase(valor.trim())) {
            return null;
        }
        try {
            return UUID.fromString(valor.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
