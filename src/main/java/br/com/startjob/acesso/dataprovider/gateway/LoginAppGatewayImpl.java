package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.gateway.LoginAppGateway;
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
}
