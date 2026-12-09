package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.enumeration.Genero;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.PasswordGateway;
import br.com.startjob.acesso.core.gateway.SalesianoGateway;
import br.com.startjob.acesso.dataprovider.entity.CargoEntity;
import br.com.startjob.acesso.dataprovider.entity.CentroCustoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.DepartamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.IntegracaoSalesianoEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PlanoEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class SalesianoGatewayImpl implements SalesianoGateway {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final SecureRandom RANDOM = new SecureRandom();

    @PersistenceContext
    private EntityManager em;

    private final PasswordGateway senhas;

    @Override
    @Transactional(readOnly = true)
    public Optional<LocalDateTime> ultimaImportacao() {
        return controle().map(IntegracaoSalesianoEntity::getUltimaImportacao);
    }

    @Override
    @Transactional
    public void gravarUltimaImportacao(LocalDateTime quando) {
        IntegracaoSalesianoEntity c = controle().orElseGet(() -> {
            IntegracaoSalesianoEntity novo = new IntegracaoSalesianoEntity();
            em.persist(novo);
            return novo;
        });
        c.setUltimaImportacao(quando);
    }

    private Optional<IntegracaoSalesianoEntity> controle() {
        return em.createQuery("select c from IntegracaoSalesianoEntity c order by c.id", IntegracaoSalesianoEntity.class)
                .setMaxResults(1).getResultList().stream().findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> cliente(String codColigada, String codFilial) {
        return em.createQuery("""
                        select c.id from ClienteEntity c
                        where (c.removido = false or c.removido is null)
                          and c.codigoFilialTotvs = :filial and c.codigoColigadaTotvs = :coligada
                        order by c.id
                        """, Long.class)
                .setParameter("filial", codFilial).setParameter("coligada", codColigada)
                .setMaxResults(1).getResultList().stream().findFirst();
    }

    @Override
    @Transactional
    public Long criarCliente(NovoCliente novo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(novo.nome());
        c.setCnpj(novo.cnpj());
        c.setCodigoColigadaTotvs(novo.codColigada());
        c.setCodigoFilialTotvs(novo.codFilial());
        c.setNomeUnidadeOrganizacional(cortar(novo.unidade(), 60));
        c.setStatus(Status.ATIVO);
        em.persist(c);

        PlanoEntity plano = new PlanoEntity();
        plano.setCliente(c);
        plano.setNome(novo.nomePlano());
        plano.setStatus(Status.ATIVO);
        plano.setPeriodicidadeCobranca("1");
        plano.setDiaVencimento(10L);
        plano.setValor(100D);
        LocalDateTime agora = LocalDateTime.now();
        plano.setInicio(agora);
        plano.setFim(agora.plusYears(5));
        em.persist(plano);

        UsuarioEntity admin = new UsuarioEntity();
        admin.setCliente(c);
        admin.setAcessaWeb(true);
        admin.setNome(c.getNome());
        admin.setStatus(Status.ATIVO);
        admin.setLogin("admin");
        byte[] aleatoria = new byte[24];
        RANDOM.nextBytes(aleatoria);
        admin.setSenha(senhas.hash(Base64.getUrlEncoder().encodeToString(aleatoria)));
        admin.setPerfil(PerfilAcesso.ADMINISTRADOR);
        em.persist(admin);
        return c.getId();
    }

    @Override
    @Transactional
    public void salvarPessoa(Long idCliente, Pessoa p) {
        ClienteEntity cliente = em.getReference(ClienteEntity.class, idCliente);
        PedestreEntity pedestre = em.createQuery("""
                        select p from PedestreEntity p
                        where p.nome = :nome and p.cpf = :cpf and p.cliente.id = :cliente
                        order by p.id
                        """, PedestreEntity.class)
                .setParameter("nome", p.nome()).setParameter("cpf", p.cpf()).setParameter("cliente", idCliente)
                .setMaxResults(1).getResultList().stream().findFirst().orElse(null);
        boolean novo = pedestre == null;
        String hoje = LocalDate.now().format(DIA);
        if (novo) {
            pedestre = new PedestreEntity();
            pedestre.setCliente(cliente);
            pedestre.setTipo(TipoPedestre.PEDESTRE);
            pedestre.setSempreLiberado(true);
            pedestre.setCodigoCartaoAcesso(p.codigoCartao());
        }
        EmpresaEntity empresa = empresa(p.empresa(), cliente);
        pedestre.setNome(p.nome());
        pedestre.setCpf(p.cpf());
        pedestre.setStatus(p.ativo() ? Status.ATIVO : Status.INATIVO);
        pedestre.setMatriculaReferencia(p.matriculaReferencia());
        pedestre.setGenero(genero(p.genero()));
        pedestre.setEmpresa(empresa);
        pedestre.setDepartamento(departamento(p.departamento(), empresa));
        if (p.cargo() != null || p.centroCusto() != null) {
            pedestre.setCargo(cargo(p.cargo(), empresa));
            pedestre.setCentroCusto(centroCusto(p.centroCusto(), empresa));
        }
        pedestre.setImportadoEducacional(true);
        pedestre.setMatricula(p.matricula());
        pedestre.setObservacoes((novo ? "Criado em: " : "Atualizado em: ") + hoje);
        if (p.credenciaisApp()) {
            credenciais(pedestre);
        }
        if (novo) {
            em.persist(pedestre);
        }
    }

    /** Login e senha = CPF para o responsável sem login, se nenhum outro cadastro já usa esse login. */
    private void credenciais(PedestreEntity p) {
        if (p.getLogin() != null && !p.getLogin().isBlank() || p.getCpf() == null) {
            return;
        }
        List<Long> outros = em.createQuery("""
                        select p.id from PedestreEntity p
                        where lower(p.login) = lower(:login) and (p.removido = false or p.removido is null)
                        """, Long.class)
                .setParameter("login", p.getCpf()).setMaxResults(2).getResultList();
        if (outros.stream().anyMatch(id -> !id.equals(p.getId()))) {
            return;
        }
        p.setLogin(p.getCpf());
        p.setSenha(senhas.hash(p.getCpf()));
        p.setPerfilApp(PerfilAcessoApp.RESPONSAVEL);
    }

    @Override
    @Transactional
    public void vincularResponsavel(Long idCliente, String cpfResponsavel, Set<String> matriculasAlunos) {
        PedestreEntity responsavel = em.createQuery("""
                        select p from PedestreEntity p
                        where p.cpf = :cpf and p.cliente.id = :cliente and (p.removido = false or p.removido is null)
                        order by p.id
                        """, PedestreEntity.class)
                .setParameter("cpf", cpfResponsavel).setParameter("cliente", idCliente)
                .setMaxResults(1).getResultList().stream().findFirst().orElse(null);
        if (responsavel == null) {
            return;
        }
        for (String matricula : matriculasAlunos) {
            PedestreEntity aluno = em.createQuery("""
                            select distinct p from PedestreEntity p left join fetch p.responsaveis
                            where p.matricula = :matricula and p.cliente.id = :cliente
                              and (p.removido = false or p.removido is null)
                            """, PedestreEntity.class)
                    .setParameter("matricula", matricula).setParameter("cliente", idCliente)
                    .setMaxResults(1).getResultList().stream().findFirst().orElse(null);
            if (aluno == null || aluno.getId().equals(responsavel.getId())
                    || aluno.getResponsaveis().stream().anyMatch(r -> r.getId().equals(responsavel.getId()))) {
                continue;
            }
            aluno.getResponsaveis().add(responsavel);
        }
    }

    private EmpresaEntity empresa(String nome, ClienteEntity cliente) {
        if (nome == null || nome.isBlank()) {
            return null;
        }
        return em.createQuery("""
                        select e from EmpresaEntity e
                        where e.nome = :nome and e.cliente.id = :cliente and (e.removido = false or e.removido is null)
                        order by e.id
                        """, EmpresaEntity.class)
                .setParameter("nome", nome).setParameter("cliente", cliente.getId())
                .setMaxResults(1).getResultList().stream().findFirst()
                .orElseGet(() -> {
                    EmpresaEntity e = new EmpresaEntity();
                    e.setNome(nome);
                    e.setCliente(cliente);
                    e.setStatus(Status.ATIVO);
                    em.persist(e);
                    return e;
                });
    }

    private DepartamentoEntity departamento(String nome, EmpresaEntity empresa) {
        if (nome == null || nome.isBlank() || empresa == null) {
            return null;
        }
        return doEmpresa(DepartamentoEntity.class, nome, empresa).orElseGet(() -> {
            DepartamentoEntity d = new DepartamentoEntity();
            d.setNome(nome);
            d.setEmpresa(empresa);
            d.setStatus(Status.ATIVO);
            em.persist(d);
            return d;
        });
    }

    private CargoEntity cargo(String nome, EmpresaEntity empresa) {
        if (nome == null || nome.isBlank() || empresa == null) {
            return null;
        }
        return doEmpresa(CargoEntity.class, nome, empresa).orElseGet(() -> {
            CargoEntity c = new CargoEntity();
            c.setNome(nome);
            c.setEmpresa(empresa);
            c.setStatus(Status.ATIVO);
            em.persist(c);
            return c;
        });
    }

    private CentroCustoEntity centroCusto(String nome, EmpresaEntity empresa) {
        if (nome == null || nome.isBlank() || empresa == null) {
            return null;
        }
        return doEmpresa(CentroCustoEntity.class, nome, empresa).orElseGet(() -> {
            CentroCustoEntity c = new CentroCustoEntity();
            c.setNome(nome);
            c.setEmpresa(empresa);
            c.setStatus(Status.ATIVO);
            em.persist(c);
            return c;
        });
    }

    private <T> Optional<T> doEmpresa(Class<T> tipo, String nome, EmpresaEntity empresa) {
        return em.createQuery("select x from " + tipo.getSimpleName()
                        + " x where x.nome = :nome and x.empresa.id = :empresa"
                        + " and (x.removido = false or x.removido is null) order by x.id", tipo)
                .setParameter("nome", nome).setParameter("empresa", empresa.getId())
                .setMaxResults(1).getResultList().stream().findFirst();
    }

    private static Genero genero(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        for (Genero g : Genero.values()) {
            if (g.name().equalsIgnoreCase(valor.trim()) || g.getDescricao().equalsIgnoreCase(valor.trim())) {
                return g;
            }
        }
        return null;
    }

    private static String cortar(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
