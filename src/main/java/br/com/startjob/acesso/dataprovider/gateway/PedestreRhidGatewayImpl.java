package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.rhid.CnpjEmpresaIgnoradoException;
import br.com.startjob.acesso.core.domain.rhid.FuncionarioExterno;
import br.com.startjob.acesso.core.domain.rhid.RhidRegras;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.PedestreRhidGateway;
import br.com.startjob.acesso.dataprovider.entity.CargoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.DepartamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.EnderecoEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class PedestreRhidGatewayImpl implements PedestreRhidGateway {

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public boolean existe(Long idCliente, FuncionarioExterno f) {
        return buscar(idCliente, f) != null;
    }

    @Override
    @Transactional
    public boolean gravar(Long idCliente, FuncionarioExterno f) {
        if (f.getNome() == null || f.getNome().isBlank()) {
            throw new IllegalArgumentException("Nome obrigatório para persistir pedestre (idExterno="
                    + f.getIdExterno() + ").");
        }
        String cpf = RhidRegras.normalizarCpf11(f.getCpf());
        if (cpf == null) {
            throw new IllegalArgumentException("CPF obrigatório com 11 dígitos para persistir pedestre ("
                    + f.getNome() + ").");
        }
        PedestreEntity p = buscar(idCliente, f);
        boolean novo = p == null;
        if (novo) {
            p = new PedestreEntity();
        }
        ClienteEntity cliente = em.getReference(ClienteEntity.class, idCliente);
        EmpresaEntity empresa = empresa(cliente, idCliente, f.getCnpjEmpresa());
        p.setNome(f.getNome());
        p.setCpf(cpf);
        if (f.getMatricula() != null && !f.getMatricula().isBlank()) {
            p.setMatricula(f.getMatricula().trim());
        }
        p.setEmail(f.getEmail());
        p.setRg(f.getRg());
        p.setTelefone(f.getTelefone());
        p.setDataNascimento(f.getDataNascimento());
        p.setCodigoExterno(f.getIdExterno());
        p.setStatus(f.getStatus() != null && f.getStatus() != 1 ? Status.INATIVO : Status.ATIVO);
        p.setCliente(cliente);
        p.setTipo(TipoPedestre.PEDESTRE);
        p.setEmpresa(empresa);
        p.setDepartamento(departamento(f.getNomeDepartamento(), empresa));
        p.setCargo(cargo(f.getNomeCargo(), empresa));
        p.setDataAlteracao(LocalDateTime.now());
        endereco(p, f);
        if (novo) {
            em.persist(p);
        }
        return novo;
    }

    private PedestreEntity buscar(Long idCliente, FuncionarioExterno f) {
        String cpf = RhidRegras.normalizarCpf11(f.getCpf());
        if (cpf != null) {
            var porCpf = em.createQuery("select p from PedestreEntity p where p.cpf = :cpf and p.cliente.id = :c "
                            + "and (p.removido = false or p.removido is null) order by p.id", PedestreEntity.class)
                    .setParameter("cpf", cpf).setParameter("c", idCliente).setMaxResults(1).getResultList();
            if (!porCpf.isEmpty()) {
                return porCpf.getFirst();
            }
        }
        if (f.getMatricula() != null && !f.getMatricula().isBlank()) {
            var porMatricula = em.createQuery("select p from PedestreEntity p where p.matricula = :m "
                            + "and p.cliente.id = :c and (p.removido = false or p.removido is null) order by p.id",
                            PedestreEntity.class)
                    .setParameter("m", f.getMatricula().trim()).setParameter("c", idCliente).setMaxResults(1)
                    .getResultList();
            if (!porMatricula.isEmpty()) {
                return porMatricula.getFirst();
            }
        }
        return null;
    }

    private EmpresaEntity empresa(ClienteEntity cliente, Long idCliente, String cnpj) {
        if (cnpj == null || cnpj.isBlank()) {
            return null;
        }
        if (RhidRegras.isCpfInformadoComoCnpj(cnpj)) {
            throw new CnpjEmpresaIgnoradoException("CNPJ da empresa inválido — CPF informado no campo CNPJ ("
                    + RhidRegras.numeros(cnpj) + ").");
        }
        String numeros = RhidRegras.normalizarCnpj14(cnpj);
        if (numeros == null) {
            return null;
        }
        for (EmpresaEntity e : em.createQuery("select e from EmpresaEntity e where e.cliente.id = :c "
                + "and e.cnpj is not null and (e.removido = false or e.removido is null)", EmpresaEntity.class)
                .setParameter("c", idCliente).getResultList()) {
            if (numeros.equals(e.getCnpj().replaceAll("\\D", ""))) {
                return e;
            }
        }
        EmpresaEntity nova = new EmpresaEntity();
        nova.setNome("CNPJ " + numeros);
        nova.setCnpj(numeros);
        nova.setCliente(cliente);
        nova.setStatus(Status.ATIVO);
        em.persist(nova);
        return nova;
    }

    private DepartamentoEntity departamento(String nome, EmpresaEntity empresa) {
        if (nome == null || nome.isBlank() || empresa == null) {
            return null;
        }
        var lista = em.createQuery("select d from DepartamentoEntity d where d.nome = :n and d.empresa = :e",
                DepartamentoEntity.class).setParameter("n", nome.trim()).setParameter("e", empresa)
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
        if (nome == null || nome.isBlank() || empresa == null) {
            return null;
        }
        var lista = em.createQuery("select c from CargoEntity c where c.nome = :n and c.empresa = :e",
                CargoEntity.class).setParameter("n", nome.trim()).setParameter("e", empresa)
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

    private static void endereco(PedestreEntity p, FuncionarioExterno f) {
        if (vazio(f.getEndereco()) && vazio(f.getBairro()) && vazio(f.getCidade()) && vazio(f.getUf())
                && vazio(f.getCep())) {
            return;
        }
        EnderecoEntity e = p.getEndereco();
        if (e == null) {
            e = new EnderecoEntity();
            p.setEndereco(e);
        }
        e.setLogradouro(f.getEndereco());
        e.setBairro(f.getBairro());
        e.setCidade(f.getCidade());
        e.setEstado(f.getUf());
        e.setCep(f.getCep());
    }

    private static boolean vazio(String v) {
        return v == null || v.isBlank();
    }
}
