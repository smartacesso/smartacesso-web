package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.ExportacaoPedestreGateway;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ExportacaoPedestreGatewayImpl implements ExportacaoPedestreGateway {

    private static final int LOTE = 500;

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<PedestreExportado> pedestres(Long idCliente, List<Long> ids, int limite) {
        String select = """
                select p.id, p.nome, p.cpf, p.matricula, e.nome, p.tipo, p.sempreLiberado
                from PedestreEntity p left join p.empresa e
                where p.cliente.id = :c\s""";
        List<Object[]> linhas = new ArrayList<>();
        if (ids == null || ids.isEmpty()) {
            linhas.addAll(em.createQuery(select + """
                            and p.tipo = :t and (p.removido = false or p.removido is null)
                            order by p.nome, p.id""", Object[].class)
                    .setParameter("c", idCliente).setParameter("t", TipoPedestre.PEDESTRE)
                    .setMaxResults(limite).getResultList());
        } else {
            for (int i = 0; i < ids.size() && linhas.size() < limite; i += LOTE) {
                linhas.addAll(em.createQuery(select + "and p.id in :ids order by p.nome, p.id", Object[].class)
                        .setParameter("c", idCliente)
                        .setParameter("ids", ids.subList(i, Math.min(ids.size(), i + LOTE)))
                        .getResultList());
            }
            linhas.sort(Comparator.comparing((Object[] l) -> l[1] == null ? "" : (String) l[1]));
        }
        return linhas.stream().limit(limite)
                .map(l -> new PedestreExportado((Long) l[0], (String) l[1], (String) l[2], (String) l[3],
                        (String) l[4], l[5] == null ? null : ((TipoPedestre) l[5]).name(), Boolean.TRUE.equals(l[6])))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FotoPedestre> fotos(Long idCliente, List<Long> ids) {
        List<FotoPedestre> r = new ArrayList<>();
        for (Long id : ids) {
            PedestreEntity p = em.find(PedestreEntity.class, id);
            if (p == null || p.getCliente() == null || !idCliente.equals(p.getCliente().getId())
                    || p.getFoto() == null || p.getFoto().length == 0) {
                continue;
            }
            r.add(new FotoPedestre(p.getId(), p.getNome(), p.getFoto()));
            em.detach(p);
        }
        return r;
    }
}
