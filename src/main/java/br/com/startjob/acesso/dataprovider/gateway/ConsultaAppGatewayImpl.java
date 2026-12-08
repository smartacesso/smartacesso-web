package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.app.ConsultasApp.AcessoApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.AvisoApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.EncomendaApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.Pagina;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.ConsultaAppGateway;
import br.com.startjob.acesso.dataprovider.entity.CorrespondenciaEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConsultaAppGatewayImpl implements ConsultaAppGateway {

    private static final String ENCOMENDA = "new br.com.startjob.acesso.core.domain.app.ConsultasApp$EncomendaApp("
            + "c.id, c.dataRecebimento, c.dataRetirada, c.tipo, c.codigoRastreio, c.confirmaRetirada, "
            + "c.nomeQuemRetirou, c.documentoQuemRetirou, d.id, d.nome) ";

    private final EntityManager em;

    @Override
    public List<Long> idsTutorados(Long pedestreId) {
        return em.createQuery("select p.id from PedestreEntity p join p.responsaveis r where r.id = :u "
                        + "and (p.removido = false or p.removido is null)", Long.class)
                .setParameter("u", pedestreId).getResultList();
    }

    @Override
    public List<Long> idsFuncionarios(Long pedestreId) {
        return em.createQuery("select p.id from PedestreEntity p where p.empresa.id = "
                        + "(select p2.empresa.id from PedestreEntity p2 where p2.id = :u) "
                        + "and (p.removido = false or p.removido is null) and p.tipo = :t", Long.class)
                .setParameter("u", pedestreId).setParameter("t", TipoPedestre.PEDESTRE).getResultList();
    }

    @Override
    public Pagina<AcessoApp> acessos(List<Long> ids, Long idCliente, LocalDateTime inicio, LocalDateTime fim,
                                     String sentido, String busca, int pagina, int tamanho) {
        if (ids == null || ids.isEmpty()) {
            return new Pagina<>(List.of(), 0);
        }
        String where = "from AcessoEntity a join a.pedestre p where a.cliente.id = :c and p.id in :ids "
                + "and (a.removido = false or a.removido is null) "
                + (inicio != null ? "and a.data >= :inicio " : "")
                + (fim != null ? "and a.data <= :fim " : "")
                + (temTexto(sentido) ? "and a.sentido = :sentido " : "")
                + (temTexto(busca) ? "and (lower(p.nome) like :busca or lower(a.local) like :busca) " : "");
        TypedQuery<AcessoApp> q = em.createQuery("select new br.com.startjob.acesso.core.domain.app."
                + "ConsultasApp$AcessoApp(a.id, a.data, a.sentido, p.nome, a.local) " + where
                + "order by a.data desc, a.id desc", AcessoApp.class);
        TypedQuery<Long> n = em.createQuery("select count(a.id) " + where, Long.class);
        for (TypedQuery<?> t : List.of(q, n)) {
            t.setParameter("c", idCliente).setParameter("ids", ids);
            if (inicio != null) {
                t.setParameter("inicio", inicio);
            }
            if (fim != null) {
                t.setParameter("fim", fim);
            }
            if (temTexto(sentido)) {
                t.setParameter("sentido", sentido.trim().toUpperCase());
            }
            if (temTexto(busca)) {
                t.setParameter("busca", "%" + busca.trim().toLowerCase() + "%");
            }
        }
        return new Pagina<>(q.setFirstResult(pagina * tamanho).setMaxResults(tamanho).getResultList(),
                n.getSingleResult());
    }

    @Override
    public long contarAcessos(List<Long> ids, Long idCliente, LocalDateTime inicio, LocalDateTime fim) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        return em.createQuery("select count(a.id) from AcessoEntity a where a.cliente.id = :c "
                        + "and a.pedestre.id in :ids and a.data >= :inicio and a.data < :fim "
                        + "and (a.removido = false or a.removido is null)", Long.class)
                .setParameter("c", idCliente).setParameter("ids", ids)
                .setParameter("inicio", inicio).setParameter("fim", fim)
                .getSingleResult();
    }

    @Override
    public Pagina<EncomendaApp> encomendas(Long pedestreId, Long idCliente, LocalDateTime inicio, LocalDateTime fim,
                                           String status, String busca, int pagina, int tamanho, boolean todas) {
        String s = status == null ? "" : status.trim().toUpperCase();
        String where = "from CorrespondenciaEntity c join c.destinatario d where c.cliente.id = :c "
                + (todas ? "" : "and d.id = :p ")
                + "and (c.removido = false or c.removido is null) "
                + (inicio != null ? "and c.dataRecebimento >= :inicio " : "")
                + (fim != null ? "and c.dataRecebimento <= :fim " : "")
                + ("DISPONIVEL".equals(s) ? "and (c.confirmaRetirada is null or c.confirmaRetirada <> 'S') " : "")
                + ("ENTREGUE".equals(s) ? "and c.confirmaRetirada = 'S' " : "")
                + (temTexto(busca) ? "and (lower(c.codigoRastreio) like :busca or lower(c.tipo) like :busca "
                + "or lower(c.nomeQuemRetirou) like :busca or lower(d.nome) like :busca) " : "");
        TypedQuery<EncomendaApp> q = em.createQuery("select " + ENCOMENDA + where + "order by c.dataRecebimento desc",
                EncomendaApp.class);
        TypedQuery<Long> n = em.createQuery("select count(c.id) " + where, Long.class);
        for (TypedQuery<?> t : List.of(q, n)) {
            t.setParameter("c", idCliente);
            if (!todas) {
                t.setParameter("p", pedestreId);
            }
            if (inicio != null) {
                t.setParameter("inicio", inicio);
            }
            if (fim != null) {
                t.setParameter("fim", fim);
            }
            if (temTexto(busca)) {
                t.setParameter("busca", "%" + busca.trim().toLowerCase() + "%");
            }
        }
        return new Pagina<>(q.setFirstResult(pagina * tamanho).setMaxResults(tamanho).getResultList(),
                n.getSingleResult());
    }

    @Override
    public long contarEncomendasPendentes(Long pedestreId, Long idCliente, boolean todas) {
        TypedQuery<Long> q = em.createQuery("select count(c.id) from CorrespondenciaEntity c where c.cliente.id = :c "
                + (todas ? "" : "and c.destinatario.id = :p ")
                + "and (c.removido = false or c.removido is null) "
                + "and (c.confirmaRetirada is null or c.confirmaRetirada <> 'S')", Long.class)
                .setParameter("c", idCliente);
        if (!todas) {
            q.setParameter("p", pedestreId);
        }
        return q.getSingleResult();
    }

    @Override
    public Optional<EncomendaApp> encomenda(Long id, Long idCliente) {
        return em.createQuery("select " + ENCOMENDA + "from CorrespondenciaEntity c join c.destinatario d "
                        + "where c.id = :id and c.cliente.id = :c and (c.removido = false or c.removido is null)",
                        EncomendaApp.class)
                .setParameter("id", id).setParameter("c", idCliente)
                .getResultStream().findFirst();
    }

    @Override
    @Transactional
    public EncomendaApp registrarRetirada(Long id, String nome, String documento, LocalDateTime quando) {
        CorrespondenciaEntity c = em.find(CorrespondenciaEntity.class, id);
        c.setConfirmaRetirada("S");
        c.setDataRetirada(quando);
        c.setNomeQuemRetirou(nome);
        c.setDocumentoQuemRetirou(documento);
        em.flush();
        return new EncomendaApp(c.getId(), c.getDataRecebimento(), c.getDataRetirada(), c.getTipo(),
                c.getCodigoRastreio(), c.getConfirmaRetirada(), c.getNomeQuemRetirou(), c.getDocumentoQuemRetirou(),
                c.getDestinatario() == null ? null : c.getDestinatario().getId(),
                c.getDestinatario() == null ? null : c.getDestinatario().getNome());
    }

    @Override
    public Pagina<AvisoApp> avisos(Long idCliente, String busca, int pagina, int tamanho) {
        String where = "from AvisoAppEntity a where a.cliente.id = :c and (a.removido = false or a.removido is null) "
                + (temTexto(busca) ? "and (lower(a.titulo) like :busca or lower(a.descricao) like :busca) " : "");
        TypedQuery<AvisoApp> q = em.createQuery("select new br.com.startjob.acesso.core.domain.app.ConsultasApp$AvisoApp("
                + "a.id, a.titulo, a.descricao, a.dataPublicacao, "
                + "case when a.imagem is not null then true else false end) " + where
                + "order by a.dataPublicacao desc, a.id desc", AvisoApp.class);
        TypedQuery<Long> n = em.createQuery("select count(a.id) " + where, Long.class);
        for (TypedQuery<?> t : List.of(q, n)) {
            t.setParameter("c", idCliente);
            if (temTexto(busca)) {
                t.setParameter("busca", "%" + busca.trim().toLowerCase() + "%");
            }
        }
        return new Pagina<>(q.setFirstResult(pagina * tamanho).setMaxResults(tamanho).getResultList(),
                n.getSingleResult());
    }

    @Override
    public Optional<byte[]> imagemAviso(Long id, Long idCliente) {
        return em.createQuery("select a.imagem from AvisoAppEntity a where a.id = :id and a.cliente.id = :c "
                        + "and (a.removido = false or a.removido is null)", byte[].class)
                .setParameter("id", id).setParameter("c", idCliente)
                .getResultStream().findFirst()
                .filter(b -> b != null && b.length > 0);
    }

    private static boolean temTexto(String s) {
        return s != null && !s.isBlank();
    }
}
