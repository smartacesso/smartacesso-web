package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.acesso.LogAcessoEstacao;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.gateway.RegistroAcessoGateway;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.MensagemEquipamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class RegistroAcessoGatewayImpl implements RegistroAcessoGateway {

    static final String REGRAS_IGNORADAS = "Regras ignoradas";

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Long resolverPedestre(Long clienteId, String uniqueId, Long idInformado) {
        if (uniqueId != null && !uniqueId.isBlank()) {
            try {
                List<Long> ids = em.createQuery("select p.id from PedestreEntity p where p.uniqueId = :u "
                                + "and p.cliente.id = :c order by p.id", Long.class)
                        .setParameter("u", UUID.fromString(uniqueId.trim())).setParameter("c", clienteId)
                        .setMaxResults(1).getResultList();
                if (!ids.isEmpty()) {
                    return ids.getFirst();
                }
            } catch (IllegalArgumentException e) {
                log.debug("uniqueId de pedestre inválido no registerlog: {}", uniqueId);
            }
        }
        if (idInformado == null) {
            return null;
        }
        // Ids provisórios da estação (epoch ms) não existem na web. O pedestre tem de ser do cliente do token.
        List<Long> ids = em.createQuery("select p.id from PedestreEntity p where p.id = :id and p.cliente.id = :c",
                        Long.class)
                .setParameter("id", idInformado).setParameter("c", clienteId).getResultList();
        return ids.isEmpty() ? null : ids.getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public String uniqueIdDoPedestre(Long idPedestre) {
        PedestreEntity p = em.find(PedestreEntity.class, idPedestre);
        return p == null || p.getUniqueId() == null ? null : p.getUniqueId().toString();
    }

    @Override
    @Transactional(readOnly = true)
    public String nomeDoPedestre(Long idPedestre) {
        PedestreEntity p = idPedestre == null ? null : em.find(PedestreEntity.class, idPedestre);
        return p == null ? null : p.getNome();
    }

    @Override
    @Transactional
    public LogAcessoEstacao.Resultado gravar(Long clienteId, LogAcessoEstacao logEstacao, Long idPedestre,
                                             long segundosIndefinido) {
        ClienteEntity cliente = em.getReference(ClienteEntity.class, clienteId);
        PedestreEntity pedestre = idPedestre == null ? null : em.find(PedestreEntity.class, idPedestre);

        if (pedestre == null) {
            if (semPedestreJaGravado(clienteId, logEstacao)) {
                log.info("Acesso sem pedestre já existe (reenvio ignorado): equipamento={} cartao={} data={}",
                        logEstacao.equipamento(), logEstacao.cartaoAcessoRecebido(), logEstacao.data());
                return resultado(logEstacao, LogAcessoEstacao.Situacao.IGNORADO, null, null);
            }
            AcessoEntity novo = novoAcesso(cliente, null, logEstacao);
            em.persist(novo);
            return resultado(logEstacao, LogAcessoEstacao.Situacao.GRAVADO, novo.getId(), null);
        }

        // Mesmo pedestre e data: a estação atualiza o NÃO GIROU quando gira (mesmo accessDate).
        // A data é comparada por segundo (ver inicioDoSegundo): reenvio com milissegundos não duplica.
        if (logEstacao.data() != null) {
            LocalDateTime inicio = inicioDoSegundo(logEstacao.data());
            AcessoEntity existente = primeiro(em.createQuery("select a from AcessoEntity a where a.pedestre.id = :p "
                    + "and a.data >= :d0 and a.data <= :d1 order by a.id", AcessoEntity.class)
                    .setParameter("p", pedestre.getId())
                    .setParameter("d0", inicio).setParameter("d1", fimDoSegundo(inicio)));
            if (existente != null) {
                if (atualizar(existente, logEstacao, pedestre, cliente)) {
                    return resultado(logEstacao, LogAcessoEstacao.Situacao.ATUALIZADO, existente.getId(), pedestre);
                }
                if (existente.getCliente() == null) {
                    existente.setCliente(cliente);
                }
                log.info("Log de acesso já existe: pedestre={} data={}", pedestre.getId(), logEstacao.data());
                return resultado(logEstacao, LogAcessoEstacao.Situacao.IGNORADO, existente.getId(), pedestre);
            }
        }

        // INDEFINIDO da mesma tentativa: o giro marca o sentido no mesmo registro.
        AcessoEntity indefinido = primeiro(em.createQuery("select a from AcessoEntity a where a.pedestre.id = :p "
                + "and a.tipo = 'INDEFINIDO' order by a.id desc", AcessoEntity.class)
                .setParameter("p", pedestre.getId()));
        if (indefinido != null && indefinido.getData() != null && logEstacao.data() != null
                && ChronoUnit.SECONDS.between(indefinido.getData(), logEstacao.data()) < segundosIndefinido) {
            if (!logEstacao.indefinido() && atualizar(indefinido, logEstacao, pedestre, cliente)) {
                return resultado(logEstacao, LogAcessoEstacao.Situacao.ATUALIZADO, indefinido.getId(), pedestre);
            }
            if (logEstacao.indefinido()) {
                return resultado(logEstacao, LogAcessoEstacao.Situacao.IGNORADO, indefinido.getId(), pedestre);
            }
        }

        if (!logEstacao.indefinido()) {
            descontarMensagens(pedestre.getId());
            boolean saida = "SAIDA".equals(logEstacao.sentido()) || Boolean.FALSE.equals(logEstacao.bloquearSaida());
            if (!REGRAS_IGNORADAS.equals(logEstacao.razao()) && saida
                    && TipoPedestre.VISITANTE.equals(pedestre.getTipo())
                    && pedestre.getDataCadastroFotoNaHikivision() == null) {
                apagarCartaoDoVisitante(pedestre);
            }
        }

        AcessoEntity novo = novoAcesso(cliente, pedestre, logEstacao);
        em.persist(novo);
        return resultado(logEstacao, LogAcessoEstacao.Situacao.GRAVADO, novo.getId(), pedestre);
    }

    /**
     * A coluna DATA é DATETIME sem fração. Até esta correção a hora chegava com milissegundos e o MySQL
     * arredondava ao gravar (09:07:07.6 virou 09:07:08), então o reenvio nunca batia com o registro e
     * gravava outro. Agora a hora chega cortada no segundo; a busca aceita o próprio segundo e o seguinte
     * para reconhecer também os registros antigos arredondados para cima.
     */
    static LocalDateTime inicioDoSegundo(LocalDateTime data) {
        return data.truncatedTo(ChronoUnit.SECONDS);
    }

    static LocalDateTime fimDoSegundo(LocalDateTime inicio) {
        return inicio.plusSeconds(1);
    }

    private boolean semPedestreJaGravado(Long clienteId, LogAcessoEstacao l) {
        if (l.data() == null) {
            return false;
        }
        StringBuilder jpql = new StringBuilder("select count(a) from AcessoEntity a where a.pedestre is null "
                + "and a.data >= :d0 and a.data <= :d1 and a.cliente.id = :c");
        jpql.append(vazio(l.equipamento()) ? " and (a.equipamento is null or a.equipamento = '')" : " and a.equipamento = :e");
        jpql.append(vazio(l.cartaoAcessoRecebido())
                ? " and (a.cartaoAcessoRecebido is null or a.cartaoAcessoRecebido = '')" : " and a.cartaoAcessoRecebido = :k");
        TypedQuery<Long> q = em.createQuery(jpql.toString(), Long.class)
                .setParameter("d0", inicioDoSegundo(l.data())).setParameter("d1", fimDoSegundo(inicioDoSegundo(l.data())))
                .setParameter("c", clienteId);
        if (!vazio(l.equipamento())) {
            q.setParameter("e", l.equipamento());
        }
        if (!vazio(l.cartaoAcessoRecebido())) {
            q.setParameter("k", l.cartaoAcessoRecebido());
        }
        return q.getSingleResult() > 0;
    }

    /** deveAtualizarAcessoWeb + atualizarAcessoExistente do legado. */
    private static boolean atualizar(AcessoEntity existente, LogAcessoEstacao l, PedestreEntity pedestre,
                                     ClienteEntity cliente) {
        boolean completaIndefinido = LogAcessoEstacao.INDEFINIDO.equalsIgnoreCase(existente.getTipo())
                && l.tipo() != null && !l.indefinido();
        boolean mudouSentido = l.sentido() != null && !Objects.equals(existente.getSentido(), l.sentido())
                && !l.indefinido();
        if (!completaIndefinido && !mudouSentido) {
            return false;
        }
        if (l.tipo() != null) {
            existente.setTipo(l.tipo());
        }
        if (l.sentido() != null) {
            existente.setSentido(l.sentido());
        }
        if (l.equipamento() != null) {
            existente.setEquipamento(l.equipamento());
        }
        if (l.razao() != null) {
            existente.setRazao(l.razao());
        }
        if (l.local() != null) {
            existente.setLocal(l.local());
        }
        if (l.cartaoAcessoRecebido() != null) {
            existente.setCartaoAcessoRecebido(l.cartaoAcessoRecebido());
        }
        if (l.data() != null) {
            existente.setData(l.data());
        }
        if (existente.getCliente() == null) {
            existente.setCliente(cliente);
        }
        existente.setPedestre(pedestre);
        return true;
    }

    /** Mensagens ATIVO, não removidas e na validade: cada acesso definido consome uma exibição. */
    private void descontarMensagens(Long idPedestre) {
        List<MensagemEquipamentoEntity> mensagens = em.createQuery("select m from MensagemEquipamentoEntity m "
                        + "where m.pedestre.id = :p and m.status = :ativo "
                        + "and (m.validade is null or m.validade >= :hoje) "
                        + "and (m.removido = false or m.removido is null) order by m.id", MensagemEquipamentoEntity.class)
                .setParameter("p", idPedestre).setParameter("ativo", Status.ATIVO)
                // o legado compara a coluna DATE com o instante atual: a validade de hoje já não conta
                .setParameter("hoje", LocalDate.now().plusDays(1))
                .getResultList();
        for (MensagemEquipamentoEntity m : mensagens) {
            if (m.getQuantidade() != null && m.getQuantidade() > 0) {
                m.setQuantidade(m.getQuantidade() - 1);
            }
        }
    }

    /**
     * Visitante sem facial: sem regra, acesso único ou último crédito, o cartão é liberado para o próximo.
     * A alteração muda o DATA_ALTERACAO do pedestre, e o cartão sai das estações no próximo sincronismo.
     */
    private void apagarCartaoDoVisitante(PedestreEntity visitante) {
        PedestreRegraEntity vinculo = primeiro(em.createQuery("select pr from PedestreRegraEntity pr "
                + "left join fetch pr.regra where pr.pedestre.id = :p "
                + "and (pr.removido = false or pr.removido is null) order by pr.id", PedestreRegraEntity.class)
                .setParameter("p", visitante.getId()));
        if (vinculo == null || vinculo.getRegra() == null) {
            visitante.setCodigoCartaoAcesso(null);
            return;
        }
        TipoRegra tipo = vinculo.getRegra().getTipo();
        if (TipoRegra.ACESSO_UNICO.equals(tipo)
                || (TipoRegra.ACESSO_CREDITO.equals(tipo) && Long.valueOf(1L).equals(vinculo.getQtdeDeCreditos()))) {
            visitante.setCodigoCartaoAcesso(null);
        }
    }

    private static AcessoEntity novoAcesso(ClienteEntity cliente, PedestreEntity pedestre, LogAcessoEstacao l) {
        AcessoEntity a = new AcessoEntity();
        a.setCliente(cliente);
        a.setPedestre(pedestre);
        a.setData(l.data());
        a.setTipo(l.tipo());
        a.setLocal(l.local());
        a.setRazao(l.razao());
        a.setSentido(l.sentido());
        a.setEquipamento(l.equipamento());
        if (!vazio(l.cartaoAcessoRecebido())) {
            a.setCartaoAcessoRecebido(l.cartaoAcessoRecebido());
        }
        return a;
    }

    private static LogAcessoEstacao.Resultado resultado(LogAcessoEstacao l, LogAcessoEstacao.Situacao s, Long idAcesso,
                                                        PedestreEntity pedestre) {
        return new LogAcessoEstacao.Resultado(l, s, idAcesso, pedestre == null ? null : pedestre.getId(),
                pedestre == null || pedestre.getUniqueId() == null ? null : pedestre.getUniqueId().toString());
    }

    private static <T> T primeiro(TypedQuery<T> q) {
        List<T> r = q.setMaxResults(1).getResultList();
        return r.isEmpty() ? null : r.getFirst();
    }

    private static boolean vazio(String s) {
        return s == null || s.trim().isEmpty();
    }
}
