package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.sincronismo.DadosSincronismo;
import br.com.startjob.acesso.core.gateway.SincronismoEstacaoGateway;
import br.com.startjob.acesso.dataprovider.entity.BaseEntity;
import br.com.startjob.acesso.dataprovider.entity.CargoEntity;
import br.com.startjob.acesso.dataprovider.entity.CentroCustoEntity;
import br.com.startjob.acesso.dataprovider.entity.DepartamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.HorarioEntity;
import br.com.startjob.acesso.dataprovider.entity.LocalEntity;
import br.com.startjob.acesso.dataprovider.entity.ParametroEntity;
import br.com.startjob.acesso.dataprovider.entity.PlanoEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

@Component
@RequiredArgsConstructor
public class SincronismoEstacaoGatewayImpl implements SincronismoEstacaoGateway {

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<DadosSincronismo.Usuario> usuarios(Long clienteId, LocalDateTime desde) {
        return em.createQuery("""
                        select u from UsuarioEntity u where u.cliente.id = :c and u.dataAlteracao >= :d
                        order by u.id asc""", UsuarioEntity.class)
                .setParameter("c", clienteId).setParameter("d", desde).getResultList().stream()
                .map(u -> new DadosSincronismo.Usuario(u.getId(), u.getEmail(), u.getLogin() != null ? u.getLogin() : "",
                        u.getStatus() != null ? u.getStatus().name() : "INATIVO",
                        u.getDataCriacao() != null ? u.getDataCriacao() : LocalDateTime.now(),
                        u.getNome() != null ? u.getNome() : "", u.getRemovido(), u.getDataRemovido(),
                        u.getPerfil() != null ? u.getPerfil().name() : null,
                        u.getCadastroSimples() != null ? u.getCadastroSimples() : Boolean.TRUE))
                .toList();
    }

    @Override
    @Transactional
    public List<DadosSincronismo.Local> locais(Long clienteId, LocalDateTime desde) {
        List<LocalEntity> locais = em.createQuery("""
                        select distinct l from LocalEntity l left join fetch l.hikivisionDeviceNames
                        where l.cliente.id = :c and l.dataAlteracao >= :d order by l.id asc""", LocalEntity.class)
                .setParameter("c", clienteId).setParameter("d", desde).getResultList();
        List<DadosSincronismo.Local> r = new ArrayList<>();
        for (LocalEntity l : locais) {
            if (l.getUuid() == null || l.getUuid().isBlank()) {
                l.setUuid(UUID.randomUUID().toString());
            }
            r.add(new DadosSincronismo.Local(l.getId(), l.getNome() != null ? l.getNome() : "", clienteId, l.getUuid(),
                    List.copyOf(l.getHikivisionDeviceNames()), l.getRemovido(), l.getDataRemovido()));
        }
        return r;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DadosSincronismo.Empresa> empresas(Long clienteId, LocalDateTime desde) {
        List<EmpresaEntity> empresas = em.createQuery("""
                        select e from EmpresaEntity e where e.cliente.id = :c and e.dataAlteracao >= :d
                        order by e.id asc""", EmpresaEntity.class)
                .setParameter("c", clienteId).setParameter("d", desde).getResultList();
        if (empresas.isEmpty()) {
            return List.of();
        }
        List<Long> ids = empresas.stream().map(EmpresaEntity::getId).toList();
        Map<Long, List<DadosSincronismo.ItemEmpresa>> cargos = porEmpresa(CargoEntity.class, ids,
                c -> c.getEmpresa().getId(), c -> item(c.getId(), c.getNome(), c.getStatus(), c));
        Map<Long, List<DadosSincronismo.ItemEmpresa>> centros = porEmpresa(CentroCustoEntity.class, ids,
                c -> c.getEmpresa().getId(), c -> item(c.getId(), c.getNome(), c.getStatus(), c));
        Map<Long, List<DadosSincronismo.ItemEmpresa>> departamentos = porEmpresa(DepartamentoEntity.class, ids,
                d -> d.getEmpresa().getId(), d -> item(d.getId(), d.getNome(), d.getStatus(), d));
        return empresas.stream().map(e -> new DadosSincronismo.Empresa(e.getId(), e.getNome(), e.getCnpj(),
                        e.getEmail(), e.getTelefone(), e.getCelular(), e.getStatus() != null ? e.getStatus().name() : null,
                        e.getRemovido(), e.getDataRemovido(), e.getAutoAtendimentoLiberado(),
                        cargos.getOrDefault(e.getId(), List.of()), centros.getOrDefault(e.getId(), List.of()),
                        departamentos.getOrDefault(e.getId(), List.of())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DadosSincronismo.Regra> regras(Long clienteId, LocalDateTime desde) {
        List<RegraEntity> regras = em.createQuery("""
                        select distinct r from RegraEntity r left join fetch r.empresa
                        where r.cliente.id = :c and r.dataAlteracao >= :d order by r.id asc""", RegraEntity.class)
                .setParameter("c", clienteId).setParameter("d", desde).getResultList();
        return mapearRegras(regras);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DadosSincronismo.Regra> regra(Long clienteId, Long id, String uniqueId) {
        UUID u = null;
        try {
            u = uniqueId == null || uniqueId.isBlank() ? null : UUID.fromString(uniqueId.trim());
        } catch (IllegalArgumentException e) {
            u = null;
        }
        if (u == null && id == null) {
            return Optional.empty();
        }
        List<RegraEntity> regras = em.createQuery("""
                        select r from RegraEntity r left join fetch r.empresa where r.cliente.id = :c
                          and (r.removido = false or r.removido is null)
                          and """ + (u != null ? " r.uniqueId = :u" : " r.id = :id") + " order by r.id", RegraEntity.class)
                .setParameter("c", clienteId)
                .setParameter(u != null ? "u" : "id", u != null ? u : id)
                .setMaxResults(1).getResultList();
        if (regras.isEmpty() && u != null && id != null) {
            return regra(clienteId, id, null);
        }
        return mapearRegras(regras).stream().findFirst();
    }

    private List<DadosSincronismo.Regra> mapearRegras(List<RegraEntity> regras) {
        if (regras.isEmpty()) {
            return List.of();
        }
        Map<Long, List<DadosSincronismo.Horario>> horarios = new HashMap<>();
        em.createQuery("select h from HorarioEntity h where h.regra.id in :ids order by h.id asc", HorarioEntity.class)
                .setParameter("ids", regras.stream().map(RegraEntity::getId).toList())
                .getResultList()
                .forEach(h -> horarios.computeIfAbsent(h.getRegra().getId(), k -> new ArrayList<>()).add(
                        new DadosSincronismo.Horario(h.getId(), h.getNome(),
                                h.getStatus() != null ? h.getStatus().name() : null, h.getDiasSemana(),
                                h.getHorarioInicio(), h.getHorarioFim(), h.getRemovido(), h.getDataRemovido(),
                                h.getQtdeDeCreditos(), h.getIdPedestreRegra(),
                                h.getUniqueId() != null ? h.getUniqueId().toString() : null)));
        return regras.stream().map(r -> new DadosSincronismo.Regra(r.getId(), r.getNome(), r.getValidade(),
                        r.getEmpresa() != null ? r.getEmpresa().getId() : null,
                        r.getTipo() != null ? r.getTipo().name() : null,
                        r.getTipoPedestre() != null ? r.getTipoPedestre().name() : null, r.getDescricao(),
                        r.getDataInicioPeriodo(), r.getDataFimPeriodo(),
                        r.getTipoEscala() != null ? r.getTipoEscala().name() : null, r.getHorarioInicioTurno(),
                        r.getQtdeDeCreditos(), r.getDiasValidadeCredito(), r.getIdTemplate(), r.getIdPlano(),
                        r.getUniqueId() != null ? r.getUniqueId().toString() : null,
                        r.getStatus() != null ? r.getStatus().name() : null, r.getRemovido(), r.getDataRemovido(),
                        horarios.containsKey(r.getId()) ? horarios.get(r.getId()) : null))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DadosSincronismo.Parametro> parametros(Long clienteId, LocalDateTime desde) {
        return em.createQuery("""
                        select p from ParametroEntity p where p.cliente.id = :c and p.dataAlteracao >= :d
                          and (p.removido = false or p.removido is null) order by p.id asc""", ParametroEntity.class)
                .setParameter("c", clienteId).setParameter("d", desde).getResultList().stream()
                .map(p -> new DadosSincronismo.Parametro(p.getId(), p.getNome(), p.getValor(), p.getDataAlteracao(),
                        p.getDataCriacao(), p.getRemovido(), p.getDataRemovido(), p.getVersao()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DadosSincronismo.Plano> planos(Long clienteId, LocalDateTime desde) {
        return em.createQuery("""
                        select p from PlanoEntity p where p.cliente.id = :c and p.dataAlteracao >= :d
                          and (p.removido = false or p.removido is null) order by p.id asc""", PlanoEntity.class)
                .setParameter("c", clienteId).setParameter("d", desde).getResultList().stream()
                .map(p -> new DadosSincronismo.Plano(p.getId(), p.getNome(),
                        p.getStatus() != null ? p.getStatus().name() : null, p.getInicio(), p.getFim(),
                        p.getPeriodicidadeCobranca(), p.getDiaVencimento(), p.getValor(), p.getDataAlteracao(),
                        p.getDataCriacao(), p.getRemovido(), p.getDataRemovido(), p.getVersao()))
                .toList();
    }

    private static DadosSincronismo.ItemEmpresa item(Long id, String nome, Enum<?> status, BaseEntity base) {
        return new DadosSincronismo.ItemEmpresa(id, nome, status != null ? status.name() : null, base.getRemovido(),
                base.getDataRemovido());
    }

    /** Todos os itens das empresas, inclusive removidos (findAllWithRemovidosByIdEmpresa do legado). */
    private <T> Map<Long, List<DadosSincronismo.ItemEmpresa>> porEmpresa(Class<T> tipo, Collection<Long> idsEmpresa,
                                                                          Function<T, Long> empresa,
                                                                          Function<T, DadosSincronismo.ItemEmpresa> item) {
        Map<Long, List<DadosSincronismo.ItemEmpresa>> r = new HashMap<>();
        em.createQuery("select x from " + tipo.getSimpleName() + " x join fetch x.empresa where x.empresa.id in :ids"
                        + " order by x.id asc", tipo)
                .setParameter("ids", idsEmpresa).getResultList()
                .forEach(x -> r.computeIfAbsent(empresa.apply(x), k -> new ArrayList<>()).add(item.apply(x)));
        return r;
    }
}
