package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.acesso.AcessoHistorico;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.HistoricoAcessoGateway;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class HistoricoAcessoGatewayImpl implements HistoricoAcessoGateway {

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<AcessoHistorico> periodo(Long idCliente, LocalDateTime de, LocalDateTime ate, int offset, int limite) {
        return em.createQuery("""
                        select a.id, a.data, p.id, p.uniqueId, p.nome, p.matricula, e.nome, p.tipo, a.tipo, a.local,
                               a.razao, a.sentido, a.equipamento, a.cartaoAcessoRecebido
                        from AcessoEntity a left join a.pedestre p left join p.empresa e
                        where a.cliente.id = :c and a.data >= :de and a.data <= :ate
                          and (a.removido = false or a.removido is null)
                          and (a.tipo is null or upper(a.tipo) <> 'INDEFINIDO')
                        order by a.data desc, a.id desc""", Object[].class)
                .setParameter("c", idCliente).setParameter("de", de).setParameter("ate", ate)
                .setFirstResult(offset).setMaxResults(limite)
                .getResultList().stream()
                .map(c -> new AcessoHistorico((Long) c[0], (LocalDateTime) c[1], (Long) c[2],
                        c[3] == null ? null : ((UUID) c[3]).toString(), (String) c[4], (String) c[5], (String) c[6],
                        (TipoPedestre) c[7], (String) c[8], (String) c[9], (String) c[10], (String) c[11],
                        (String) c[12], (String) c[13]))
                .toList();
    }
}
