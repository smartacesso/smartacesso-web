package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.permanencia.EntradaAberta;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.AlertaPermanenciaGateway;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.AlertaPermanenciaEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class AlertaPermanenciaGatewayImpl implements AlertaPermanenciaGateway {

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Map<Long, String> minutosPorCliente() {
        Map<Long, String> r = new LinkedHashMap<>();
        em.createQuery("""
                        select p.cliente.id, p.valor from ParametroEntity p
                        where p.nome = :n and p.cliente is not null and (p.removido = false or p.removido is null)""",
                        Object[].class)
                .setParameter("n", ParametroCatalogo.MINUTOS_ALERTA_PERMANENCIA.getNomePersistido())
                .getResultList()
                .forEach(l -> r.putIfAbsent((Long) l[0], (String) l[1]));
        return r;
    }

    /**
     * Mesma regra do AcessoEntity.findDentroAgora do legado (última entrada ATIVO da pessoa, sem saída
     * ATIVO depois), limitada à janela que interessa ao alerta e sem as entradas já avisadas.
     */
    @Override
    @Transactional(readOnly = true)
    public List<EntradaAberta> entradasAbertasSemAlerta(Long idCliente, LocalDateTime desde, LocalDateTime ate) {
        return abertas(idCliente, desde, ate, true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EntradaAberta> entradasAbertas(Long idCliente, LocalDateTime desde, LocalDateTime ate) {
        return abertas(idCliente, desde, ate, false);
    }

    private List<EntradaAberta> abertas(Long idCliente, LocalDateTime desde, LocalDateTime ate, boolean semAlerta) {
        return em.createQuery("""
                        select new br.com.startjob.acesso.core.domain.permanencia.EntradaAberta(
                            a.id, p.id, p.nome, a.data)
                        from AcessoEntity a join a.pedestre p
                        where a.cliente.id = :c and a.sentido = 'ENTRADA' and a.tipo = 'ATIVO'
                          and a.data >= :desde and a.data <= :ate
                          and not exists (select s.id from AcessoEntity s
                              where s.pedestre.id = p.id and s.sentido = 'SAIDA' and s.tipo = 'ATIVO'
                                and s.data > a.data)
                          and a.data = (select max(e.data) from AcessoEntity e
                              where e.pedestre.id = p.id and e.cliente.id = :c
                                and e.sentido = 'ENTRADA' and e.tipo = 'ATIVO')
                        """ + (semAlerta ? """
                          and not exists (select al.id from AlertaPermanenciaEntity al
                              where al.acesso.id = a.id and (al.removido = false or al.removido is null))
                        """ : "") + "order by a.data", EntradaAberta.class)
                .setParameter("c", idCliente)
                .setParameter("desde", desde)
                .setParameter("ate", ate)
                .getResultList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> destinatariosDaPessoa(Long idPedestre) {
        List<Long> ids = new ArrayList<>(em.createQuery("""
                        select r.id from PedestreEntity p join p.responsaveis r
                        where p.id = :p and r.perfilApp = :resp and r.id <> p.id
                          and (p.removido = false or p.removido is null)
                          and (r.removido = false or r.removido is null)""", Long.class)
                .setParameter("p", idPedestre)
                .setParameter("resp", PerfilAcessoApp.RESPONSAVEL)
                .getResultList());
        ids.addAll(em.createQuery("""
                        select g.id from PedestreEntity p, PedestreEntity g
                        where p.id = :p and p.tipo = :tipo and p.empresa is not null
                          and g.empresa.id = p.empresa.id and g.perfilApp = :ger and g.id <> p.id
                          and (p.removido = false or p.removido is null)
                          and (g.removido = false or g.removido is null)""", Long.class)
                .setParameter("p", idPedestre)
                .setParameter("tipo", TipoPedestre.PEDESTRE)
                .setParameter("ger", PerfilAcessoApp.GERENCIAL)
                .getResultList());
        return ids;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> gerenciaisDoCliente(Long idCliente) {
        return em.createQuery("""
                        select g.id from PedestreEntity g
                        where g.cliente.id = :c and g.perfilApp = :ger
                          and (g.removido = false or g.removido is null)""", Long.class)
                .setParameter("c", idCliente)
                .setParameter("ger", PerfilAcessoApp.GERENCIAL)
                .getResultList();
    }

    @Override
    @Transactional
    public void registrarAlerta(Long idCliente, Long idAcesso, LocalDateTime quando) {
        AlertaPermanenciaEntity a = new AlertaPermanenciaEntity();
        a.setCliente(em.getReference(ClienteEntity.class, idCliente));
        a.setAcesso(em.getReference(AcessoEntity.class, idAcesso));
        a.setDataAlerta(quando);
        em.persist(a);
    }
}
