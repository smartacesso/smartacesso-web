package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.gateway.UniqueIdPedestreGateway;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * SQL nativo de propósito: no banco do legado há UNIQUE_ID vazio (''), que o mapeamento UUID não lê.
 * O SQL é o mesmo em MySQL, SQL Server e Oracle (no Oracle '' é NULL e o {@code is null} já cobre).
 */
@Component
@RequiredArgsConstructor
public class UniqueIdPedestreGatewayImpl implements UniqueIdPedestreGateway {

    private final EntityManager em;

    @Override
    @Transactional
    public String garantir(Long idCliente, Long idPedestre) {
        String atual = atual(idCliente, idPedestre);
        if (atual == null) {
            return null;
        }
        if (!atual.isBlank()) {
            return atual.trim();
        }
        String novo = UUID.randomUUID().toString();
        int linhas = em.createNativeQuery("""
                        update TB_PEDESTRE set UNIQUE_ID = :u, DATA_ALTERACAO = :agora
                        where ID_PEDESTRE = :id and ID_CLIENTE = :c and (UNIQUE_ID is null or UNIQUE_ID = '')""")
                .setParameter("u", novo).setParameter("agora", LocalDateTime.now())
                .setParameter("id", idPedestre).setParameter("c", idCliente)
                .executeUpdate();
        if (linhas > 0) {
            return novo;
        }
        String depois = atual(idCliente, idPedestre);
        return depois == null || depois.isBlank() ? null : depois.trim();
    }

    @Override
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<Long> semUniqueId(Long idCliente) {
        List<Number> ids = em.createNativeQuery("""
                        select ID_PEDESTRE from TB_PEDESTRE
                        where ID_CLIENTE = :c and (UNIQUE_ID is null or UNIQUE_ID = '')""")
                .setParameter("c", idCliente).getResultList();
        return ids.stream().map(Number::longValue).toList();
    }

    /** "" quando o pedestre existe sem unique id; null quando não é do cliente. */
    @SuppressWarnings("unchecked")
    private String atual(Long idCliente, Long idPedestre) {
        List<Object> r = em.createNativeQuery("""
                        select coalesce(UNIQUE_ID, '') from TB_PEDESTRE where ID_PEDESTRE = :id and ID_CLIENTE = :c""")
                .setParameter("id", idPedestre).setParameter("c", idCliente)
                .setMaxResults(1).getResultList();
        if (r.isEmpty()) {
            return null;
        }
        // No Oracle '' é NULL: o coalesce volta nulo e o pedestre continua "sem unique id".
        Object v = r.getFirst();
        return v == null ? "" : v.toString();
    }
}
