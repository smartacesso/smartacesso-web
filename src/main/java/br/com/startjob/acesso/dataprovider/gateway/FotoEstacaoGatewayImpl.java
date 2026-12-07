package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.gateway.FotoEstacaoGateway;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FotoEstacaoGatewayImpl implements FotoEstacaoGateway {

    private final EntityManager em;

    @Override
    public List<Long> idsComFotoAlterada(Long idCliente, LocalDateTime desde) {
        return em.createQuery("select p.id from PedestreEntity p where p.cliente.id = :c and (p.dataAlteracaoFoto > :d "
                        + "or (p.dataAlteracaoFoto is null and p.dataCriacao > :d)) order by p.id", Long.class)
                .setParameter("c", idCliente).setParameter("d", desde).getResultList();
    }

    @Override
    public Map<Long, byte[]> fotos(Long idCliente, List<Long> ids) {
        Map<Long, byte[]> r = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return r;
        }
        for (Object[] c : em.createQuery("select p.id, p.foto from PedestreEntity p where p.id in :ids "
                        + "and p.cliente.id = :c order by p.id", Object[].class)
                .setParameter("ids", ids).setParameter("c", idCliente).getResultList()) {
            r.put((Long) c[0], (byte[]) c[1]);
        }
        return r;
    }
}
