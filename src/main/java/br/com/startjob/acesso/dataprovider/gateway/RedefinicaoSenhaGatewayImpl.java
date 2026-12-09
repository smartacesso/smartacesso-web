package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.RedefinicaoSenhaGateway;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Component
public class RedefinicaoSenhaGatewayImpl implements RedefinicaoSenhaGateway {

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<Conta> ativosPorEmail(String email) {
        return em.createQuery("""
                        select new br.com.startjob.acesso.core.gateway.RedefinicaoSenhaGateway$Conta(
                            u.id, u.nome, u.login, u.email, c.nome, c.nomeUnidadeOrganizacional)
                        from UsuarioEntity u left join u.cliente c
                        where lower(trim(u.email)) = :email
                          and (u.removido = false or u.removido is null)
                          and (u.status is null or u.status = :ativo)
                        order by u.id
                        """, Conta.class)
                .setParameter("email", email.trim().toLowerCase())
                .setParameter("ativo", Status.ATIVO)
                .setMaxResults(5)
                .getResultList();
    }

    @Override
    @Transactional
    public void gravarToken(Long idUsuario, String token) {
        em.createQuery("update UsuarioEntity u set u.token = :t, u.dataAlteracao = :agora where u.id = :id")
                .setParameter("t", token).setParameter("agora", LocalDateTime.now()).setParameter("id", idUsuario)
                .executeUpdate();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> token(Long idUsuario) {
        return em.createQuery("""
                        select u.token from UsuarioEntity u
                        where u.id = :id and (u.removido = false or u.removido is null)
                          and (u.status is null or u.status = :ativo)
                        """, String.class)
                .setParameter("id", idUsuario).setParameter("ativo", Status.ATIVO)
                .getResultList().stream().filter(java.util.Objects::nonNull).findFirst();
    }

    @Override
    @Transactional
    public void trocarSenha(Long idUsuario, String hash) {
        em.createQuery("update UsuarioEntity u set u.senha = :s, u.token = null, u.dataAlteracao = :agora "
                        + "where u.id = :id")
                .setParameter("s", hash).setParameter("agora", LocalDateTime.now()).setParameter("id", idUsuario)
                .executeUpdate();
    }
}
