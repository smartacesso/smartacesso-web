package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.relatorio.ContagemBruta;
import br.com.startjob.acesso.core.domain.relatorio.EventoPresenca;
import br.com.startjob.acesso.core.domain.relatorio.FiltroAcessos;
import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.domain.relatorio.NegacaoBruta;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Consultas JPQL sobre TB_ACESSO. Todas começam por cliente e período, que é o índice
 * idx_acesso_relatorio_base (ID_CLIENTE, DATA) do legado.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AcessoConsultaGatewayImpl implements AcessoConsultaGateway {

    private static final String FROM = " from AcessoEntity a left join a.pedestre p left join p.empresa e ";

    private static final int LOTE_IDS = 1000;

    /** Acima disso o filtro por pessoa volta à busca direta no nome. */
    static final int MAX_PESSOAS_NO_FILTRO = 2000;

    private static final String DO_PEDESTRE = " where a.cliente.id = :cliente and p.id = :pedestre"
            + " and (a.removido = false or a.removido is null)";

    private final EntityManager em;

    @Override
    public Page<LinhaAcesso> buscar(FiltroAcessos filtro, Pageable pageable) {
        Where w = where(filtro);
        TypedQuery<LinhaAcesso> q = em.createQuery(
                "select new br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso("
                        + "a.id, a.data, p.id, p.nome, p.tipo, p.matricula, e.nome, a.equipamento, a.local, "
                        + "a.sentido, a.tipo, a.razao, a.cartaoAcessoRecebido)"
                        + FROM + w.jpql + " order by a.data desc, a.id desc", LinhaAcesso.class);
        w.aplicar(q);
        q.setFirstResult((int) pageable.getOffset());
        q.setMaxResults(pageable.getPageSize());
        List<LinhaAcesso> linhas = q.getResultList();
        long total = linhas.size() < pageable.getPageSize() && pageable.getOffset() == 0
                ? linhas.size()
                : contar(filtro);
        return new PageImpl<>(linhas, pageable, total);
    }

    @Override
    public List<LinhaAcesso> proximoLote(FiltroAcessos filtro, LinhaAcesso depoisDe, int limite) {
        Where w = where(filtro);
        String jpql = w.jpql;
        if (depoisDe != null) {
            jpql += " and (a.data < :ultimaData or (a.data = :ultimaData and a.id < :ultimoId))";
        }
        TypedQuery<LinhaAcesso> q = em.createQuery(
                "select new br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso("
                        + "a.id, a.data, p.id, p.nome, p.tipo, p.matricula, e.nome, a.equipamento, a.local, "
                        + "a.sentido, a.tipo, a.razao, a.cartaoAcessoRecebido)"
                        + FROM + jpql + " order by a.data desc, a.id desc", LinhaAcesso.class);
        w.aplicar(q);
        if (depoisDe != null) {
            q.setParameter("ultimaData", depoisDe.data());
            q.setParameter("ultimoId", depoisDe.id());
        }
        q.setMaxResults(limite);
        return q.getResultList();
    }

    @Override
    public long contar(FiltroAcessos filtro) {
        Where w = where(filtro);
        TypedQuery<Long> q = em.createQuery("select count(a)" + FROM + w.jpql, Long.class);
        w.aplicar(q);
        return q.getSingleResult();
    }

    @Override
    public long contarPessoas(FiltroAcessos filtro) {
        Where w = where(filtro);
        TypedQuery<Long> q = em.createQuery("select count(distinct p.id)" + FROM + w.jpql, Long.class);
        w.aplicar(q);
        return q.getSingleResult();
    }

    @Override
    public List<ContagemBruta> contarPorHora(FiltroAcessos filtro) {
        return agrupar(filtro, "extract(hour from a.data)");
    }

    @Override
    public List<ContagemBruta> contarPorDia(FiltroAcessos filtro) {
        return agrupar(filtro, "cast(a.data as LocalDate)");
    }

    @Override
    public List<ContagemBruta> contarPorEquipamento(FiltroAcessos filtro) {
        return agrupar(filtro, "a.equipamento");
    }

    @Override
    public List<ContagemBruta> contarPorRazao(FiltroAcessos filtro) {
        return agrupar(filtro, "a.razao");
    }

    @Override
    public List<NegacaoBruta> contarPorPessoaERazao(FiltroAcessos filtro) {
        Where w = where(filtro);
        String cartao = "case when p.id is null then a.cartaoAcessoRecebido else null end";
        TypedQuery<NegacaoBruta> q = em.createQuery(
                "select new br.com.startjob.acesso.core.domain.relatorio.NegacaoBruta("
                        + "p.id, p.nome, p.tipo, p.matricula, e.nome, " + cartao + ", a.razao, count(a))"
                        + FROM + w.jpql
                        + " group by p.id, p.nome, p.tipo, p.matricula, e.nome, " + cartao + ", a.razao",
                NegacaoBruta.class);
        w.aplicar(q);
        return q.getResultList();
    }

    @Override
    public List<EventoPresenca> passagensLiberadas(Long idCliente, LocalDateTime inicio, LocalDateTime fim,
                                                   OrigemAcesso origem, Long idEmpresa) {
        boolean porTipo = origem == OrigemAcesso.PEDESTRE || origem == OrigemAcesso.VISITANTE;
        StringBuilder jpql = new StringBuilder(
                "select new br.com.startjob.acesso.core.domain.relatorio.EventoPresenca(a.id, p.id, a.sentido, a.data) "
                        + "from AcessoEntity a join a.pedestre p "
                        + "where a.cliente.id = :cliente and a.data >= :inicio and a.data < :fim "
                        + "and (a.removido = false or a.removido is null) and a.tipo = 'ATIVO'");
        if (porTipo) {
            jpql.append(" and p.tipo = :tipoPedestre");
        }
        if (idEmpresa != null) {
            jpql.append(" and p.empresa.id = :empresa");
        }
        jpql.append(" order by a.data asc, a.id asc");
        TypedQuery<EventoPresenca> q = em.createQuery(jpql.toString(), EventoPresenca.class)
                .setParameter("cliente", idCliente)
                .setParameter("inicio", inicio)
                .setParameter("fim", fim);
        if (porTipo) {
            q.setParameter("tipoPedestre",
                    origem == OrigemAcesso.VISITANTE ? TipoPedestre.VISITANTE : TipoPedestre.PEDESTRE);
        }
        if (idEmpresa != null) {
            q.setParameter("empresa", idEmpresa);
        }
        return q.getResultList();
    }

    @Override
    public List<LinhaAcesso> linhasPorId(Long idCliente, Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Long> todos = List.copyOf(ids);
        List<LinhaAcesso> linhas = new ArrayList<>(todos.size());
        for (int i = 0; i < todos.size(); i += LOTE_IDS) {
            linhas.addAll(em.createQuery(
                            "select new br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso("
                                    + "a.id, a.data, p.id, p.nome, p.tipo, p.matricula, e.nome, a.equipamento, a.local, "
                                    + "a.sentido, a.tipo, a.razao, a.cartaoAcessoRecebido)"
                                    + FROM + " where a.cliente.id = :cliente and a.id in :ids", LinhaAcesso.class)
                    .setParameter("cliente", idCliente)
                    .setParameter("ids", todos.subList(i, Math.min(i + LOTE_IDS, todos.size())))
                    .getResultList());
        }
        return linhas;
    }

    @Override
    public List<LinhaAcesso> ultimosDoPedestre(Long idCliente, Long idPedestre, int limite) {
        return em.createQuery(
                        "select new br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso("
                                + "a.id, a.data, p.id, p.nome, p.tipo, p.matricula, e.nome, a.equipamento, a.local, "
                                + "a.sentido, a.tipo, a.razao, a.cartaoAcessoRecebido)"
                                + FROM + DO_PEDESTRE + " order by a.data desc, a.id desc", LinhaAcesso.class)
                .setParameter("cliente", idCliente)
                .setParameter("pedestre", idPedestre)
                .setMaxResults(limite)
                .getResultList();
    }

    @Override
    public List<ContagemBruta> porDiaDoPedestre(Long idCliente, Long idPedestre, LocalDateTime inicio, LocalDateTime fim) {
        return agruparDoPedestre(idCliente, idPedestre, inicio, fim, "cast(a.data as LocalDate)", "");
    }

    @Override
    public List<ContagemBruta> negacoesDoPedestrePorRazao(Long idCliente, Long idPedestre, LocalDateTime inicio,
                                                          LocalDateTime fim) {
        return agruparDoPedestre(idCliente, idPedestre, inicio, fim, "a.razao", " and a.tipo = 'INATIVO'");
    }

    @Override
    public List<EventoPresenca> passagensDoPedestre(Long idCliente, Long idPedestre, LocalDateTime inicio,
                                                    LocalDateTime fim) {
        return em.createQuery(
                        "select new br.com.startjob.acesso.core.domain.relatorio.EventoPresenca(a.id, p.id, a.sentido, a.data)"
                                + FROM + DO_PEDESTRE + " and a.data >= :inicio and a.data < :fim and a.tipo = 'ATIVO'"
                                + " order by a.data asc, a.id asc", EventoPresenca.class)
                .setParameter("cliente", idCliente)
                .setParameter("pedestre", idPedestre)
                .setParameter("inicio", inicio)
                .setParameter("fim", fim)
                .getResultList();
    }

    private List<ContagemBruta> agruparDoPedestre(Long idCliente, Long idPedestre, LocalDateTime inicio,
                                                  LocalDateTime fim, String chave, String extra) {
        return em.createQuery("select " + chave + ", a.tipo, count(a)" + FROM + DO_PEDESTRE
                                + " and a.data >= :inicio and a.data < :fim" + extra
                                + " group by " + chave + ", a.tipo", Object[].class)
                .setParameter("cliente", idCliente)
                .setParameter("pedestre", idPedestre)
                .setParameter("inicio", inicio)
                .setParameter("fim", fim)
                .getResultList().stream()
                .map(r -> new ContagemBruta(r[0] == null ? null : r[0].toString(),
                        (String) r[1], ((Number) r[2]).longValue()))
                .toList();
    }

    @Override
    public Optional<LocalDateTime> ultimoRegistroRecebido(Long idCliente) {
        return Optional.ofNullable(em.createQuery(
                        "select max(a.dataCriacao) from AcessoEntity a where a.cliente.id = :cliente", LocalDateTime.class)
                .setParameter("cliente", idCliente)
                .getSingleResult());
    }

    @Override
    public List<String> equipamentos(Long idCliente, LocalDateTime desde) {
        return em.createQuery(
                        "select distinct a.equipamento from AcessoEntity a "
                                + "where a.cliente.id = :cliente and a.data >= :desde and a.equipamento is not null "
                                + "order by a.equipamento", String.class)
                .setParameter("cliente", idCliente)
                .setParameter("desde", desde)
                .getResultList();
    }

    @Override
    public java.util.Map<String, LocalDateTime> ultimoAcessoPorEquipamento(Long idCliente, LocalDateTime desde) {
        java.util.Map<String, LocalDateTime> r = new java.util.LinkedHashMap<>();
        em.createQuery("select a.equipamento, max(a.data) from AcessoEntity a where a.cliente.id = :cliente "
                        + "and a.data >= :desde and a.equipamento is not null group by a.equipamento", Object[].class)
                .setParameter("cliente", idCliente)
                .setParameter("desde", desde)
                .getResultList()
                .forEach(l -> r.put((String) l[0], (LocalDateTime) l[1]));
        return r;
    }

    @Override
    public java.util.Map<String, LocalDateTime> ultimoGiroPorEquipamento(Long idCliente, LocalDateTime desde) {
        java.util.Map<String, LocalDateTime> r = new java.util.LinkedHashMap<>();
        em.createQuery("select a.equipamento, max(a.data) from AcessoEntity a where a.cliente.id = :cliente "
                        + "and a.data >= :desde and a.equipamento is not null and a.tipo = 'ATIVO' "
                        + "group by a.equipamento", Object[].class)
                .setParameter("cliente", idCliente).setParameter("desde", desde)
                .getResultList().forEach(l -> r.put((String) l[0], (LocalDateTime) l[1]));
        return r;
    }

    @Override
    public java.util.Map<String, Long> girosPorEquipamento(Long idCliente, LocalDateTime desde) {
        java.util.Map<String, Long> r = new java.util.LinkedHashMap<>();
        em.createQuery("select a.equipamento, count(a) from AcessoEntity a where a.cliente.id = :cliente "
                        + "and a.data >= :desde and a.equipamento is not null and a.tipo = 'ATIVO' "
                        + "group by a.equipamento", Object[].class)
                .setParameter("cliente", idCliente).setParameter("desde", desde)
                .getResultList().forEach(l -> r.put((String) l[0], (Long) l[1]));
        return r;
    }

    private List<ContagemBruta> agrupar(FiltroAcessos filtro, String chave) {
        Where w = where(filtro);
        TypedQuery<Object[]> q = em.createQuery(
                "select " + chave + ", a.tipo, count(a)" + FROM + w.jpql
                        + " group by " + chave + ", a.tipo", Object[].class);
        w.aplicar(q);
        return q.getResultList().stream()
                .map(r -> new ContagemBruta(r[0] == null ? null : r[0].toString(),
                        (String) r[1], ((Number) r[2]).longValue()))
                .toList();
    }

    private Where where(FiltroAcessos f) {
        Objects.requireNonNull(f.idCliente(), "cliente");
        Objects.requireNonNull(f.inicio(), "inicio");
        Objects.requireNonNull(f.fim(), "fim");

        StringBuilder sb = new StringBuilder(
                " where a.cliente.id = :cliente and a.data >= :inicio and a.data < :fim"
                        + " and (a.removido = false or a.removido is null)");
        Map<String, Object> params = new HashMap<>();
        params.put("cliente", f.idCliente());
        params.put("inicio", f.inicio());
        params.put("fim", f.fim());

        if (f.tipo() != null) {
            sb.append(" and a.tipo = :tipo");
            params.put("tipo", f.tipo().name());
        }
        if (f.sentido() != null) {
            sb.append(" and a.sentido = :sentido");
            params.put("sentido", f.sentido());
        }
        if (f.equipamento() != null) {
            sb.append(" and a.equipamento = :equipamento");
            params.put("equipamento", f.equipamento());
        }
        if (f.origem() != null) {
            switch (f.origem()) {
                case LIBERACAO_MANUAL -> sb.append(" and a.pedestre is null and (a.tipo is null or a.tipo <> 'INATIVO')");
                case NAO_IDENTIFICADO -> sb.append(" and a.pedestre is null and a.tipo = 'INATIVO'");
                case PEDESTRE -> {
                    sb.append(" and p.tipo = :tipoPedestre");
                    params.put("tipoPedestre", TipoPedestre.PEDESTRE);
                }
                case VISITANTE -> {
                    sb.append(" and p.tipo = :tipoPedestre");
                    params.put("tipoPedestre", TipoPedestre.VISITANTE);
                }
            }
        }
        if (f.idEmpresa() != null) {
            sb.append(" and e.id = :empresa");
            params.put("empresa", f.idEmpresa());
        }
        if (f.nome() != null) {
            filtrarPorPessoa(f, sb, params);
        }
        return new Where(sb.toString(), params);
    }

    /**
     * Antes o texto era procurado no nome de cada passagem do período (join com o pedestre e LIKE com
     * curinga no começo). Num período de meses eram centenas de milhares de linhas, repetidas pela lista,
     * pelo total e por cada gráfico: passava de 60 s e o Nginx devolvia 504. Agora as pessoas são achadas
     * no cadastro e as passagens são buscadas pelo índice de ID_PEDESTRE. O cartão recebido (cartão
     * desconhecido, sem pedestre) só entra quando o texto é só número, porque esse OR não usa índice.
     */
    private void filtrarPorPessoa(FiltroAcessos f, StringBuilder sb, Map<String, Object> params) {
        String texto = f.nome().trim();
        List<Long> ids = em.createQuery("select p.id from PedestreEntity p where p.cliente.id = :cliente"
                        + " and (lower(p.nome) like :nome or p.matricula = :nomeExato)", Long.class)
                .setParameter("cliente", f.idCliente())
                .setParameter("nome", "%" + texto.toLowerCase() + "%")
                .setParameter("nomeExato", texto)
                .setMaxResults(MAX_PESSOAS_NO_FILTRO + 1)
                .getResultList();
        boolean soNumero = texto.matches("\\d+");
        if (ids.size() > MAX_PESSOAS_NO_FILTRO) {
            // Texto muito genérico ("a"): a lista de ids ficaria enorme; volta para a busca direta.
            sb.append(" and (lower(p.nome) like :nome or p.matricula = :nomeExato"
                    + (soNumero ? " or a.cartaoAcessoRecebido = :nomeExato" : "") + ")");
            params.put("nome", "%" + texto.toLowerCase() + "%");
            params.put("nomeExato", texto);
            return;
        }
        List<Long> alvo = ids.isEmpty() ? List.of(-1L) : ids;
        if (soNumero) {
            sb.append(" and (a.pedestre.id in :pessoas or a.cartaoAcessoRecebido = :nomeExato)");
            params.put("nomeExato", texto);
        } else {
            sb.append(" and a.pedestre.id in :pessoas");
        }
        params.put("pessoas", alvo);
    }

    private record Where(String jpql, Map<String, Object> params) {
        void aplicar(TypedQuery<?> q) {
            params.forEach(q::setParameter);
        }
    }
}
