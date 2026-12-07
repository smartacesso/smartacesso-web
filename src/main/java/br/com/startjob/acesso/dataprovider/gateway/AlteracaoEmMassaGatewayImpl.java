package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.AgendamentoLiberacaoPendente;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.RegraAlteracaoEmMassaInput;
import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.AlteracaoEmMassaGateway;
import br.com.startjob.acesso.dataprovider.entity.CargoEntity;
import br.com.startjob.acesso.dataprovider.entity.CentroCustoEntity;
import br.com.startjob.acesso.dataprovider.entity.DepartamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
import br.com.startjob.acesso.dataprovider.repository.PedestreRegraRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import br.com.startjob.acesso.dataprovider.repository.RegraRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaUpdate;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Implementação JPA/Criteria portável (MySQL, SQL Server, H2) para operações em lote
 * de alteração em massa e verificação de agendamentos de liberação.
 */
@RequiredArgsConstructor
@Component
public class AlteracaoEmMassaGatewayImpl implements AlteracaoEmMassaGateway {

    /**
     * Tamanho de lote mantido abaixo do limite de 2100 parâmetros do SQL Server
     * e otimizado para batching em MySQL/Hibernate.
     */
    static final int BATCH_SIZE = 500;

    private final PedestreRepository pedestreRepository;
    private final PedestreRegraRepository pedestreRegraRepository;
    private final RegraRepository regraRepository;
    private final EntityManager entityManager;

    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public java.util.List<PedestreMassa> pedestresParaMassa(Long idCliente, String nome, Long idEmpresa, int limite) {
        String filtro = nome == null ? "" : nome.trim().toLowerCase();
        return entityManager.createQuery("""
                        select p.id, p.nome, e.nome, p.sempreLiberado from PedestreEntity p left join p.empresa e
                        where p.cliente.id = :c and p.tipo = :t and (p.removido = false or p.removido is null)
                          and (:n = '' or lower(p.nome) like :like)
                          and (:e is null or e.id = :e)
                        order by p.nome, p.id""", Object[].class)
                .setParameter("c", idCliente)
                .setParameter("t", br.com.startjob.acesso.core.enumeration.TipoPedestre.PEDESTRE)
                .setParameter("n", filtro).setParameter("like", "%" + filtro + "%")
                .setParameter("e", idEmpresa)
                .setMaxResults(limite).getResultList().stream()
                .map(c -> new PedestreMassa((Long) c[0], (String) c[1], c[2] == null ? "" : (String) c[2],
                        Boolean.TRUE.equals(c[3])))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findIdsPedestresElegiveis(Long idCliente, List<Long> idsCandidatos) {
        if (idCliente == null || idsCandidatos == null || idsCandidatos.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> elegiveis = new ArrayList<>();
        for (List<Long> lote : particionar(idsCandidatos, BATCH_SIZE)) {
            elegiveis.addAll(pedestreRepository.findIdsPedestresElegiveisAlteracaoEmMassa(idCliente, lote));
        }
        return elegiveis;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findIdsPedestresPorFiltro(Long idCliente, PedestreFiltro filtro, List<Long> idsExcluidos) {
        if (idCliente == null) {
            return Collections.emptyList();
        }
        PedestreFiltro f = filtro != null ? filtro : new PedestreFiltro();
        List<Long> ids = pedestreRepository.findIdsPedestresParaAlteracaoEmMassaPorFiltro(
                idCliente,
                f.getMatricula(),
                f.getCodigoCartaoAcesso(),
                f.getNome(),
                f.getContato(),
                f.getCpf(),
                f.getRg(),
                f.getIdEmpresa(),
                f.getIdDepartamento(),
                f.getIdCentroCusto(),
                f.getIdCargo(),
                f.getUuidLocal(),
                f.getStatus(),
                f.getPossuiFoto()
        );
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        if (idsExcluidos == null || idsExcluidos.isEmpty()) {
            return ids;
        }
        Set<Long> excluidosSet = new HashSet<>(idsExcluidos);
        return ids.stream().filter(id -> !excluidosSet.contains(id)).toList();
    }

    @Override
    @Transactional
    public int aplicarAlteracaoEmMassa(
            Long idCliente,
            List<Long> idsPedestres,
            Long idEmpresa,
            Long idDepartamento,
            Long idCentroCusto,
            Long idCargo,
            Boolean sempreLiberado,
            RegraAlteracaoEmMassaInput regra,
            LocalDateTime agora
    ) {
        if (idCliente == null || idsPedestres == null || idsPedestres.isEmpty()) {
            return 0;
        }

        LocalDateTime referenciaAgora = agora != null ? agora : LocalDateTime.now();
        int totalAtualizados = 0;

        for (List<Long> lote : particionar(idsPedestres, BATCH_SIZE)) {
            if (regra != null && regra.getIdRegra() != null) {
                pedestreRegraRepository.desativarRegrasAtivasPorPedestres(lote, referenciaAgora);
                inserirNovasRegrasEmLote(lote, regra);
            }

            totalAtualizados += executarUpdateConsolidadoPedestres(
                    idCliente,
                    lote,
                    idEmpresa,
                    idDepartamento,
                    idCentroCusto,
                    idCargo,
                    sempreLiberado,
                    referenciaAgora
            );
        }

        return totalAtualizados;
    }

    @Override
    @Transactional
    public int aplicarAgendamentoJustificativaEmMassa(
            Long idCliente,
            List<Long> idsPedestres,
            LocalDateTime dataInicio,
            LocalDateTime dataFim,
            String justificativa,
            String observacoes,
            boolean liberarAgora,
            LocalDateTime agora
    ) {
        if (idCliente == null || idsPedestres == null || idsPedestres.isEmpty()) {
            return 0;
        }
        LocalDateTime referenciaAgora = agora != null ? agora : LocalDateTime.now();
        int totalAtualizados = 0;

        for (List<Long> lote : particionar(idsPedestres, BATCH_SIZE)) {
            if (liberarAgora) {
                totalAtualizados += pedestreRepository.aplicarAgendamentoComLiberacaoEmLote(
                        idCliente, lote, dataInicio, dataFim, justificativa, observacoes, referenciaAgora);
            } else {
                totalAtualizados += pedestreRepository.aplicarAgendamentoFuturoEmLote(
                        idCliente, lote, dataInicio, dataFim, justificativa, observacoes, referenciaAgora);
            }
        }
        return totalAtualizados;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AgendamentoLiberacaoPendente> buscarAgendamentosProntosAfterId(
            Long lastId,
            LocalDateTime agora,
            int limite
    ) {
        int tamanho = limite > 0 ? limite : 200;
        long cursor = lastId != null ? lastId : 0L;
        return pedestreRepository.buscarAgendamentosProntosAfterId(
                cursor, agora, PageRequest.of(0, tamanho));
    }

    @Override
    @Transactional
    public int ativarAgendamento(Long idPedestre, String observacoes, LocalDateTime agora) {
        if (idPedestre == null) {
            return 0;
        }
        return pedestreRepository.ativarAgendamento(idPedestre, observacoes, agora);
    }

    @Override
    @Transactional
    public int expirarAgendamentosEmLote(List<Long> idsPedestres, String observacoes, LocalDateTime agora) {
        if (idsPedestres == null || idsPedestres.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (List<Long> lote : particionar(idsPedestres, BATCH_SIZE)) {
            total += pedestreRepository.expirarAgendamentosEmLote(lote, observacoes, agora);
        }
        return total;
    }

    private int executarUpdateConsolidadoPedestres(
            Long idCliente,
            List<Long> loteIds,
            Long idEmpresa,
            Long idDepartamento,
            Long idCentroCusto,
            Long idCargo,
            Boolean sempreLiberado,
            LocalDateTime agora
    ) {
        entityManager.flush();

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaUpdate<PedestreEntity> update = cb.createCriteriaUpdate(PedestreEntity.class);
        Root<PedestreEntity> root = update.from(PedestreEntity.class);

        if (idEmpresa != null) {
            update.set("empresa", entityManager.getReference(EmpresaEntity.class, idEmpresa));
            if (idDepartamento != null) {
                update.set("departamento", entityManager.getReference(DepartamentoEntity.class, idDepartamento));
            }
            if (idCentroCusto != null) {
                update.set("centroCusto", entityManager.getReference(CentroCustoEntity.class, idCentroCusto));
            }
            if (idCargo != null) {
                update.set("cargo", entityManager.getReference(CargoEntity.class, idCargo));
            }
        }

        if (sempreLiberado != null) {
            update.set("sempreLiberado", sempreLiberado);
        }

        update.set("dataAlteracao", agora);
        update.set(root.<Integer>get("versao"), cb.sum(cb.coalesce(root.<Integer>get("versao"), 0), 1));

        Predicate naoRemovido = cb.or(cb.isFalse(root.get("removido")), cb.isNull(root.get("removido")));
        update.where(cb.and(
                cb.equal(root.get("cliente").get("id"), idCliente),
                cb.equal(root.get("tipo"), TipoPedestre.PEDESTRE),
                naoRemovido,
                root.get("id").in(loteIds)
        ));

        int updated = entityManager.createQuery(update).executeUpdate();
        entityManager.clear();
        return updated;
    }

    private void inserirNovasRegrasEmLote(List<Long> loteIds, RegraAlteracaoEmMassaInput regraInput) {
        RegraEntity regraRef = regraRepository.getReferenceById(regraInput.getIdRegra());
        List<PedestreRegraEntity> novasRegras = new ArrayList<>(loteIds.size());

        for (Long idPedestre : loteIds) {
            PedestreRegraEntity entity = new PedestreRegraEntity();
            entity.setPedestre(pedestreRepository.getReferenceById(idPedestre));
            entity.setRegra(regraRef);
            entity.setValidade(regraInput.getValidade());
            entity.setQtdeDeCreditos(regraInput.getQtdeDeCreditos());
            entity.setQtdeTotalDeCreditos(regraInput.getQtdeTotalDeCreditos());
            entity.setDiasValidadeCredito(regraInput.getDiasValidadeCredito());
            entity.setDataInicioPeriodo(regraInput.getDataInicioPeriodo());
            entity.setDataFimPeriodo(regraInput.getDataFimPeriodo());
            entity.setDataInicioEscala3_3(regraInput.getDataInicioEscala3_3());
            entity.setBloqueado(false);
            entity.setRemovido(false);
            novasRegras.add(entity);
        }

        pedestreRegraRepository.saveAll(novasRegras);
        entityManager.flush();
    }

    private static <T> List<List<T>> particionar(List<T> lista, int tamanho) {
        List<List<T>> lotes = new ArrayList<>();
        for (int i = 0; i < lista.size(); i += tamanho) {
            lotes.add(lista.subList(i, Math.min(i + tamanho, lista.size())));
        }
        return lotes;
    }
}
