package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.relatorio.PedidoExcecao;
import br.com.startjob.acesso.core.gateway.SolicitacaoLiberacaoGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.SolicitacaoLiberacaoEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SolicitacaoLiberacaoGatewayImpl implements SolicitacaoLiberacaoGateway {

    private final EntityManager em;

    @Override
    public List<PedidoExcecao> listar(Long idCliente, LocalDateTime inicio, LocalDateTime fim, String equipamento,
                                      int limite) {
        TypedQuery<PedidoExcecao> q = em.createQuery(
                "select new br.com.startjob.acesso.core.domain.relatorio.PedidoExcecao("
                        + "s.id, s.dataPedido, p.id, p.nome, p.tipo, p.matricula, s.cartao, s.equipamento, "
                        + "s.idEstacao, s.motivo, s.status, ap.nome, s.motivoDecisao, s.dataDecisao) "
                        + "from SolicitacaoLiberacaoEntity s left join s.pedestre p left join s.aprovador ap "
                        + "where s.cliente.id = :cliente and s.dataPedido >= :inicio and s.dataPedido < :fim "
                        + "and (s.removido = false or s.removido is null) "
                        + (equipamento == null ? "" : "and s.equipamento = :equipamento ")
                        + "order by s.dataPedido desc, s.id desc", PedidoExcecao.class)
                .setParameter("cliente", idCliente)
                .setParameter("inicio", inicio)
                .setParameter("fim", fim)
                .setMaxResults(limite);
        if (equipamento != null) {
            q.setParameter("equipamento", equipamento);
        }
        return q.getResultList();
    }

    @Override
    @Transactional
    public PedidoCriado criar(Long idCliente, Long idPedestre, String equipamento, Long idEstacao, String motivo,
                              String cartao, LocalDateTime quando) {
        SolicitacaoLiberacaoEntity pedido = new SolicitacaoLiberacaoEntity();
        pedido.setCliente(em.getReference(ClienteEntity.class, idCliente));
        if (idPedestre != null) {
            PedestreEntity p = em.find(PedestreEntity.class, idPedestre);
            if (p != null && p.getCliente() != null && idCliente.equals(p.getCliente().getId())) {
                pedido.setPedestre(p);
            }
        }
        pedido.setEquipamento(equipamento);
        pedido.setIdEstacao(idEstacao);
        pedido.setMotivo(motivo);
        pedido.setStatus("PENDENTE");
        pedido.setDataPedido(quando);
        pedido.setCartao(cartao);
        em.persist(pedido);
        return new PedidoCriado(pedido.getId(), pedido.getPedestre() == null ? null : pedido.getPedestre().getNome());
    }
}
