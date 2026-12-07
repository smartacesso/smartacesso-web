package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.DuplicidadeEstacaoGateway;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DuplicidadeEstacaoGatewayImpl implements DuplicidadeEstacaoGateway {

    private static final Map<String, String> CAMPOS = Map.of("CPF", "p.cpf", "RG", "p.rg", "MATRICULA", "p.matricula");

    private final EntityManager em;

    @Override
    public List<Long[]> ativosCom(Long idCliente, String campo, List<String> valores) {
        String coluna = CAMPOS.get(campo);
        if (coluna == null || valores.isEmpty()) {
            return List.of();
        }
        return linhas(em.createQuery("select p.id, p.idTemp from PedestreEntity p where " + coluna + " in :v "
                        + "and p.cliente.id = :c and p.status = :s and (p.removido = false or p.removido is null)",
                        Object[].class)
                .setParameter("v", valores).setParameter("c", idCliente).setParameter("s", Status.ATIVO)
                .getResultList());
    }

    @Override
    public List<Long[]> ativosComCartao(Long idCliente, String cartaoNormalizado) {
        return linhas(em.createQuery("select p.id, p.idTemp from PedestreEntity p "
                        + "where trim(leading '0' from p.codigoCartaoAcesso) = :k and p.cliente.id = :c "
                        + "and p.status = :s and (p.removido = false or p.removido is null) order by p.id desc",
                        Object[].class)
                .setParameter("k", cartaoNormalizado).setParameter("c", idCliente).setParameter("s", Status.ATIVO)
                .setMaxResults(5).getResultList());
    }

    private static List<Long[]> linhas(List<Object[]> r) {
        return r.stream().map(c -> new Long[]{(Long) c[0], (Long) c[1]}).toList();
    }
}
