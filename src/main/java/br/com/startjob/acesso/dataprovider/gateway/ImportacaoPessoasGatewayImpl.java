package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.importacao.LinhaImportacao;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.ImportacaoPessoasGateway;
import br.com.startjob.acesso.dataprovider.entity.CargoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.DepartamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ImportacaoPessoasGatewayImpl implements ImportacaoPessoasGateway {

    private static final String ATIVO = "(p.removido = false or p.removido is null)";

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> porCpf(Long idCliente, String cpf) {
        return um("select p.id from PedestreEntity p where p.cliente.id = :c and p.cpf = :v and " + ATIVO, idCliente,
                cpf);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> porMatricula(Long idCliente, String matricula) {
        return um("select p.id from PedestreEntity p where p.cliente.id = :c and p.matricula = :v and " + ATIVO,
                idCliente, matricula);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> empresaPorNome(Long idCliente, String nome) {
        return em.createQuery("select e.id from EmpresaEntity e where e.cliente.id = :c and lower(e.nome) = :n "
                        + "and (e.removido = false or e.removido is null) order by e.id", Long.class)
                .setParameter("c", idCliente).setParameter("n", nome.trim().toLowerCase())
                .setMaxResults(1).getResultStream().findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> donoDoCartao(Long idCliente, String cartao) {
        String semZeros = cartao.replaceFirst("^0+(?!$)", "");
        return em.createQuery("select p.id, p.codigoCartaoAcesso from PedestreEntity p where p.cliente.id = :c "
                        + "and p.codigoCartaoAcesso like :fim and " + ATIVO, Object[].class)
                .setParameter("c", idCliente).setParameter("fim", "%" + semZeros)
                .getResultStream()
                .filter(l -> l[1] != null && ((String) l[1]).replaceFirst("^0+(?!$)", "").equals(semZeros))
                .map(l -> (Long) l[0]).findFirst();
    }

    @Override
    @Transactional
    public Long gravar(Long idCliente, LinhaImportacao l) {
        PedestreEntity p = l.idPessoa() == null ? new PedestreEntity() : em.find(PedestreEntity.class, l.idPessoa());
        boolean novo = l.idPessoa() == null;
        if (novo) {
            p.setCliente(em.getReference(ClienteEntity.class, idCliente));
            p.setStatus(Status.ATIVO);
            p.setTipo(l.tipo());
            p.setObservacoes(l.observacao() != null ? l.observacao() : "Importado em " + LocalDate.now());
        } else if (l.observacao() != null) {
            p.setObservacoes(l.observacao());
        }
        p.setNome(l.nome().trim().toUpperCase());
        // Campo vazio na planilha não apaga o que está gravado.
        if (l.cpf() != null) {
            p.setCpf(l.cpf());
        }
        if (l.matricula() != null) {
            p.setMatricula(l.matricula());
        }
        if (l.cartao() != null) {
            p.setCodigoCartaoAcesso(l.cartao());
        }
        if (l.email() != null) {
            p.setEmail(l.email());
        }
        if (l.celular() != null) {
            p.setCelular(l.celular());
        }
        if (l.telefone() != null) {
            p.setTelefone(l.telefone());
        }
        if (l.idEmpresa() != null) {
            EmpresaEntity empresa = em.find(EmpresaEntity.class, l.idEmpresa());
            p.setEmpresa(empresa);
            if (l.departamento() != null) {
                p.setDepartamento(departamento(l.departamento(), empresa));
            }
            if (l.cargo() != null) {
                p.setCargo(cargo(l.cargo(), empresa));
            }
        }
        p.setDataAlteracao(LocalDateTime.now());
        if (novo) {
            em.persist(p);
        }
        em.flush();
        return p.getId();
    }

    private Optional<Long> um(String jpql, Long idCliente, String valor) {
        return em.createQuery(jpql + " order by p.id", Long.class).setParameter("c", idCliente)
                .setParameter("v", valor).setMaxResults(1).getResultStream().findFirst();
    }

    private DepartamentoEntity departamento(String nome, EmpresaEntity empresa) {
        var lista = em.createQuery("select d from DepartamentoEntity d where lower(d.nome) = :n and d.empresa = :e",
                DepartamentoEntity.class).setParameter("n", nome.trim().toLowerCase()).setParameter("e", empresa)
                .setMaxResults(1).getResultList();
        if (!lista.isEmpty()) {
            return lista.getFirst();
        }
        DepartamentoEntity d = new DepartamentoEntity();
        d.setNome(nome.trim());
        d.setEmpresa(empresa);
        d.setStatus(Status.ATIVO);
        em.persist(d);
        return d;
    }

    private CargoEntity cargo(String nome, EmpresaEntity empresa) {
        var lista = em.createQuery("select c from CargoEntity c where lower(c.nome) = :n and c.empresa = :e",
                CargoEntity.class).setParameter("n", nome.trim().toLowerCase()).setParameter("e", empresa)
                .setMaxResults(1).getResultList();
        if (!lista.isEmpty()) {
            return lista.getFirst();
        }
        CargoEntity c = new CargoEntity();
        c.setNome(nome.trim());
        c.setEmpresa(empresa);
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }
}
