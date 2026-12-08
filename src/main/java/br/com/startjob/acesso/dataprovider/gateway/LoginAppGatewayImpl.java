package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.gateway.LoginAppGateway;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class LoginAppGatewayImpl implements LoginAppGateway {

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> idPorLogin(String login) {
        return em.createQuery("select p.id from PedestreEntity p where p.login = :login "
                        + "and (p.removido = false or p.removido is null)", Long.class)
                .setParameter("login", login)
                .setMaxResults(1)
                .getResultStream().findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PessoaSugerida> sugerirPorEmail(Long idCliente, String email) {
        return em.createQuery("select new br.com.startjob.acesso.core.gateway.LoginAppGateway$PessoaSugerida("
                        + "p.id, p.nome, p.matricula) from PedestreEntity p where p.cliente.id = :cliente "
                        + "and lower(p.email) = :email and (p.removido = false or p.removido is null) order by p.id",
                        PessoaSugerida.class)
                .setParameter("cliente", idCliente)
                .setParameter("email", email.trim().toLowerCase())
                .setMaxResults(1)
                .getResultStream().findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean pertenceAoCliente(Long idPedestre, Long idCliente) {
        return !em.createQuery("select p.id from PedestreEntity p where p.id = :id and p.cliente.id = :cliente "
                        + "and (p.removido = false or p.removido is null)", Long.class)
                .setParameter("id", idPedestre)
                .setParameter("cliente", idCliente)
                .getResultList().isEmpty();
    }

    @Override
    @Transactional
    public void vincular(Long idPedestre, String login, String senhaCifrada, PerfilAcessoApp perfil, String email) {
        PedestreEntity p = em.find(PedestreEntity.class, idPedestre);
        p.setLogin(login);
        p.setSenha(senhaCifrada);
        p.setPerfilApp(perfil);
        if ((p.getEmail() == null || p.getEmail().isBlank()) && email != null && !email.isBlank()) {
            p.setEmail(email.trim());
        }
        p.setDataAlteracao(LocalDateTime.now());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean pedidoPendentePorLogin(Long idCliente, String login) {
        return existePedido(idCliente, "lower(c.loginApp) = :v", login);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean pedidoPendentePorEmail(Long idCliente, String email) {
        return existePedido(idCliente, "lower(c.emailApp) = :v", email);
    }

    private boolean existePedido(Long idCliente, String condicao, String valor) {
        return !em.createQuery("select c.id from CadastroExternoEntity c where c.cliente.id = :cliente "
                        + "and c.tipo = :tipo and c.statusCadastroExterno = :status and " + condicao, Long.class)
                .setParameter("cliente", idCliente)
                .setParameter("tipo", TipoCadastroExterno.APP_LOGIN)
                .setParameter("status", StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .setParameter("v", valor)
                .setMaxResults(1).getResultList().isEmpty();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PessoaComEmail> pessoaPorEmail(Long idCliente, String email) {
        return em.createQuery("select p from PedestreEntity p where p.cliente.id = :cliente "
                        + "and lower(p.email) = :email order by p.id", PedestreEntity.class)
                .setParameter("cliente", idCliente)
                .setParameter("email", email)
                .setMaxResults(1)
                .getResultStream().findFirst()
                .map(p -> new PessoaComEmail(p.getId(), p.getLogin() != null && !p.getLogin().isBlank()
                        && p.getPerfilApp() != null));
    }

    @Override
    @Transactional
    public void gravarPedido(Long idCliente, String nome, String email, String login, String senhaCifrada,
                             Long idSugerido) {
        CadastroExternoEntity c = new CadastroExternoEntity();
        c.setCliente(em.getReference(ClienteEntity.class, idCliente));
        if (idSugerido != null) {
            c.setPedestre(em.getReference(PedestreEntity.class, idSugerido));
        }
        c.setTipo(TipoCadastroExterno.APP_LOGIN);
        c.setStatusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO);
        c.setNomeVisitante(nome);
        c.setEmailApp(email);
        c.setLoginApp(login);
        c.setSenhaApp(senhaCifrada);
        em.persist(c);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ContaApp> conta(Long idPedestre, Long idCliente) {
        return em.createQuery("select p from PedestreEntity p join fetch p.cliente c where p.id = :id "
                        + "and c.id = :cliente", PedestreEntity.class)
                .setParameter("id", idPedestre)
                .setParameter("cliente", idCliente)
                .getResultStream().findFirst()
                .map(p -> new ContaApp(p.getId(), p.getNome(), p.getLogin(), p.getSenha(),
                        p.getCliente().getNomeUnidadeOrganizacional()));
    }

    @Override
    @Transactional
    public void atualizarCredenciais(Long idPedestre, String login, String senhaCifrada) {
        PedestreEntity p = em.find(PedestreEntity.class, idPedestre);
        if (login != null) {
            p.setLogin(login);
        }
        if (senhaCifrada != null) {
            p.setSenha(senhaCifrada);
        }
        p.setDataAlteracao(LocalDateTime.now());
    }
}
