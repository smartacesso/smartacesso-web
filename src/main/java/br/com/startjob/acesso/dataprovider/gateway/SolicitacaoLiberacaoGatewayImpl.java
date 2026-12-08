package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.relatorio.PedidoExcecao;
import br.com.startjob.acesso.core.gateway.SolicitacaoLiberacaoGateway;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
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

    @Override
    public List<PedidoPendente> pendentes(Long idCliente) {
        return em.createQuery("select s from SolicitacaoLiberacaoEntity s left join fetch s.pedestre "
                        + "where s.cliente.id = :c and s.status = 'PENDENTE' "
                        + "and (s.removido = false or s.removido is null) order by s.dataPedido desc",
                        SolicitacaoLiberacaoEntity.class)
                .setParameter("c", idCliente).getResultList().stream()
                .map(s -> new PedidoPendente(s.getId(), s.getPedestre() != null ? s.getPedestre().getNome() : s.getCartao(),
                        s.getEquipamento(), s.getMotivo(), s.getDataPedido()))
                .toList();
    }

    @Override
    @Transactional
    public java.util.Optional<Decisao> decidir(Long idCliente, Long id, Long idAprovador, boolean aprovar,
                                               String motivo, LocalDateTime quando) {
        SolicitacaoLiberacaoEntity s = em.createQuery("select s from SolicitacaoLiberacaoEntity s "
                        + "where s.id = :id and s.cliente.id = :c", SolicitacaoLiberacaoEntity.class)
                .setParameter("id", id).setParameter("c", idCliente)
                .getResultStream().findFirst().orElse(null);
        if (s == null) {
            return java.util.Optional.empty();
        }
        if (!"PENDENTE".equals(s.getStatus())) {
            return java.util.Optional.of(new Decisao(s.getId(), s.getStatus(), s.getEquipamento(), s.getIdEstacao(),
                    false));
        }
        s.setMotivoDecisao(motivo);
        s.setDataDecisao(quando);
        if (idAprovador != null) {
            PedestreEntity aprovador = em.find(PedestreEntity.class, idAprovador);
            if (aprovador != null && aprovador.getCliente() != null
                    && idCliente.equals(aprovador.getCliente().getId())) {
                s.setAprovador(aprovador);
            }
        }
        if (!aprovar) {
            s.setStatus("RECUSADA");
        } else {
            AcessoEntity a = new AcessoEntity();
            a.setCliente(s.getCliente());
            a.setPedestre(s.getPedestre());
            a.setData(quando);
            a.setTipo("ATIVO");
            a.setEquipamento(s.getEquipamento());
            String razao = "Excecao " + s.getId() + ": " + motivo;
            a.setRazao(razao.length() > 100 ? razao.substring(0, 100) : razao);
            a.setSentido("ENTRADA");
            em.persist(a);
            s.setAcesso(a);
            s.setStatus("APROVADA");
        }
        return java.util.Optional.of(new Decisao(s.getId(), s.getStatus(), s.getEquipamento(), s.getIdEstacao(), true));
    }
}
