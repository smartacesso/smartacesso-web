package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.gateway.CotaGateway;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CotaGatewayImpl implements CotaGateway {

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> cotasDoMes(Long idCliente, int mes0, int ano) {
        Map<Long, Long> cotas = new HashMap<>();
        for (Object[] r : em.createQuery("select hc.pedestre.id, hc.cotaMensal from HistoricoCotaEntity hc "
                        + "where hc.pedestre.cliente.id = :cliente and hc.mes = :mes and hc.ano = :ano "
                        + "and (hc.removido = false or hc.removido is null) order by hc.id", Object[].class)
                .setParameter("cliente", idCliente)
                .setParameter("mes", mes0)
                .setParameter("ano", ano)
                .getResultList()) {
            if (r[1] != null) {
                cotas.put((Long) r[0], ((Number) r[1]).longValue());
            }
        }
        return cotas;
    }
}
