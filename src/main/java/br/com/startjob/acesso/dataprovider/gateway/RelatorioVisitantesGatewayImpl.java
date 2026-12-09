package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.relatorio.RelatorioVisitantes.Visitante;
import br.com.startjob.acesso.core.gateway.RelatorioVisitantesGateway;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RelatorioVisitantesGatewayImpl implements RelatorioVisitantesGateway {

    private static final int LOTE = 500;

    private final EntityManager em;

    @Override
    public List<Visitante> visitantes(Long idCliente, Collection<Long> ids) {
        List<Long> lista = new ArrayList<>(ids);
        List<Visitante> r = new ArrayList<>();
        for (int i = 0; i < lista.size(); i += LOTE) {
            r.addAll(em.createQuery("""
                            select new br.com.startjob.acesso.core.domain.relatorio.RelatorioVisitantes$Visitante(
                                p.id, p.nome, p.cpf, e.id, coalesce(e.nome, p.empresaVisitada), u.nome)
                            from PedestreEntity p left join p.empresaVisitadaRef e left join p.usuario u
                            where p.cliente.id = :c and p.id in :ids""", Visitante.class)
                    .setParameter("c", idCliente)
                    .setParameter("ids", lista.subList(i, Math.min(lista.size(), i + LOTE)))
                    .getResultList());
        }
        return r;
    }
}
