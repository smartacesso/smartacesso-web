package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.pedestre.AlteracaoEmLote;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.regra.Horario;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.PedestreLoteGateway;
import br.com.startjob.acesso.dataprovider.entity.CargoEntity;
import br.com.startjob.acesso.dataprovider.entity.CentroCustoEntity;
import br.com.startjob.acesso.dataprovider.entity.DepartamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.HorarioEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Alteração em lote pelas entidades (não por UPDATE direto), para valer o mesmo que o cadastro
 * individual: DATA_ALTERACAO e VERSAO atualizadas, UNIQUE_ID nos horários novos e regras antigas
 * removidas logicamente, como no PedestreEJB.alterarEmMassa do legado.
 */
@Component
@RequiredArgsConstructor
public class PedestreLoteGatewayImpl implements PedestreLoteGateway {

    private static final int LOTE = 500;

    private final EntityManager em;

    @Override
    @Transactional
    public int alterar(Long idCliente, TipoPedestre tipo, List<Long> ids, AlteracaoEmLote a) {
        int alterados = 0;
        LocalDateTime agora = LocalDateTime.now();
        for (int i = 0; i < ids.size(); i += LOTE) {
            List<PedestreEntity> pedestres = em.createQuery(
                            "select p from PedestreEntity p where p.cliente.id = :cliente and p.tipo = :tipo "
                                    + "and p.id in :ids and (p.removido = false or p.removido is null)",
                            PedestreEntity.class)
                    .setParameter("cliente", idCliente)
                    .setParameter("tipo", tipo)
                    .setParameter("ids", ids.subList(i, Math.min(i + LOTE, ids.size())))
                    .getResultList();
            if (a.regra() != null && !pedestres.isEmpty()) {
                removerRegrasAtivas(pedestres, agora);
            }
            for (PedestreEntity p : pedestres) {
                aplicar(p, a, agora);
                alterados++;
            }
            em.flush();
            em.clear();
        }
        return alterados;
    }

    private void aplicar(PedestreEntity p, AlteracaoEmLote a, LocalDateTime agora) {
        if (a.status() != null) {
            p.setStatus(a.status());
        }
        if (a.trocarEmpresa()) {
            p.setEmpresa(a.idEmpresa() == null ? null : em.getReference(EmpresaEntity.class, a.idEmpresa()));
            p.setDepartamento(a.idDepartamento() == null ? null
                    : em.getReference(DepartamentoEntity.class, a.idDepartamento()));
            p.setCentroCusto(a.idCentroCusto() == null ? null
                    : em.getReference(CentroCustoEntity.class, a.idCentroCusto()));
            p.setCargo(a.idCargo() == null ? null : em.getReference(CargoEntity.class, a.idCargo()));
        }
        if (a.sempreLiberado() != null) {
            p.setSempreLiberado(a.sempreLiberado());
        }
        if (a.regra() != null) {
            em.persist(novaRegra(p, a.regra()));
        }
        // Mudança só nas regras não suja o pedestre: a data precisa mudar para a estação baixar de novo.
        p.setDataAlteracao(agora);
    }

    /** Pela consulta, e não pela coleção do pedestre, para valer mesmo com a coleção já carregada. */
    private void removerRegrasAtivas(List<PedestreEntity> pedestres, LocalDateTime agora) {
        List<PedestreRegraEntity> ativas = em.createQuery(
                        "select pr from PedestreRegraEntity pr where pr.pedestre in :pedestres "
                                + "and (pr.removido = false or pr.removido is null)", PedestreRegraEntity.class)
                .setParameter("pedestres", pedestres)
                .getResultList();
        for (PedestreRegraEntity pr : ativas) {
            pr.setRemovido(true);
            pr.setDataRemovido(agora);
        }
    }

    private PedestreRegraEntity novaRegra(PedestreEntity p, PedestreRegra modelo) {
        PedestreRegraEntity pr = new PedestreRegraEntity();
        pr.setPedestre(p);
        pr.setRegra(em.getReference(RegraEntity.class, modelo.getRegra().getId()));
        pr.setValidade(modelo.getValidade());
        pr.setQtdeDeCreditos(modelo.getQtdeDeCreditos());
        pr.setQtdeTotalDeCreditos(modelo.getQtdeTotalDeCreditos());
        pr.setDiasValidadeCredito(modelo.getDiasValidadeCredito());
        pr.setDataInicioPeriodo(modelo.getDataInicioPeriodo());
        pr.setDataFimPeriodo(modelo.getDataFimPeriodo());
        pr.setDataInicioEscala3_3(modelo.getDataInicioEscala3_3());
        pr.setRemovido(false);
        List<HorarioEntity> horarios = new ArrayList<>();
        if (modelo.getHorarios() != null) {
            for (Horario h : modelo.getHorarios()) {
                HorarioEntity he = new HorarioEntity();
                he.setNome(h.getNome());
                he.setStatus(h.getStatus());
                he.setDiasSemana(h.getDiasSemana());
                he.setHorarioInicio(h.getHorarioInicio());
                he.setHorarioFim(h.getHorarioFim());
                he.setQtdeDeCreditos(h.getQtdeDeCreditos());
                he.setRemovido(false);
                horarios.add(he);
            }
        }
        pr.setHorarios(horarios);
        return pr;
    }
}
