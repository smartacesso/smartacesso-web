package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.responsavel.ResponsavelCadastro;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.ResponsavelCadastroGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.ResponsavelEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ResponsavelCadastroGatewayImpl implements ResponsavelCadastroGateway {

    private static final String ATIVO = " and (r.removido = false or r.removido is null)";

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<ResponsavelCadastro> listar(Long idCliente, String busca) {
        boolean filtra = busca != null && !busca.isBlank();
        String digitos = filtra ? busca.replaceAll("\\D", "") : "";
        var q = em.createQuery("select r from ResponsavelEntity r where r.cliente.id = :cliente" + ATIVO
                + (filtra ? " and (lower(r.nome) like :nome or lower(r.login) like :nome"
                + (digitos.isEmpty() ? "" : " or r.cpf like :cpf") + ")" : "")
                + " order by r.nome, r.id", ResponsavelEntity.class).setParameter("cliente", idCliente);
        if (filtra) {
            q.setParameter("nome", "%" + busca.trim().toLowerCase() + "%");
            if (!digitos.isEmpty()) {
                q.setParameter("cpf", "%" + digitos + "%");
            }
        }
        List<ResponsavelEntity> lista = q.setMaxResults(1000).getResultList();
        Map<Long, Long> dependentes = new HashMap<>();
        for (Object[] r : em.createQuery("select re.id, count(p) from PedestreEntity p join p.responsaveisEntidade re "
                        + "where re.cliente.id = :cliente and (p.removido = false or p.removido is null) group by re.id",
                Object[].class).setParameter("cliente", idCliente).getResultList()) {
            dependentes.put((Long) r[0], ((Number) r[1]).longValue());
        }
        return lista.stream().map(r -> paraDominio(r, dependentes.getOrDefault(r.getId(), 0L))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ResponsavelCadastro> buscar(Long idCliente, Long id) {
        return entidade(idCliente, id).map(r -> paraDominio(r, 0L));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean loginEmUso(Long idCliente, String login, Long excetoId) {
        boolean outroResponsavel = em.createQuery("select r.id from ResponsavelEntity r where r.cliente.id = :cliente "
                        + "and lower(r.login) = :login" + ATIVO, Long.class)
                .setParameter("cliente", idCliente)
                .setParameter("login", login.toLowerCase())
                .getResultStream().anyMatch(id -> !id.equals(excetoId));
        boolean outroUsuario = em.createQuery("select u.perfil from UsuarioEntity u where u.cliente.id = :cliente "
                        + "and lower(u.login) = :login and (u.removido = false or u.removido is null)", PerfilAcesso.class)
                .setParameter("cliente", idCliente)
                .setParameter("login", login.toLowerCase())
                .getResultStream().anyMatch(perfil -> perfil != PerfilAcesso.RESPONSAVEL);
        return outroResponsavel || outroUsuario;
    }

    @Override
    @Transactional
    public ResponsavelCadastro salvar(Long idCliente, ResponsavelCadastro d, String senhaCifrada) {
        ResponsavelEntity r;
        String loginAnterior = null;
        if (d.id() == null) {
            r = new ResponsavelEntity();
            r.setCliente(em.getReference(ClienteEntity.class, idCliente));
            r.setRemovido(false);
        } else {
            r = entidade(idCliente, d.id()).orElseThrow();
            loginAnterior = r.getLogin();
        }
        r.setNome(d.nome());
        r.setEmail(d.email());
        r.setCpf(d.cpf());
        r.setRg(d.rg());
        r.setCelular(d.celular());
        r.setDataNascimento(d.dataNascimento());
        r.setDescricao(d.descricao());
        r.setStatus(d.status() == null ? Status.ATIVO : d.status());
        r.setLogin(d.login());
        if (senhaCifrada != null) {
            r.setPassword(senhaCifrada);
        }
        if (r.getId() == null) {
            em.persist(r);
        }
        atualizarUsuario(idCliente, r, loginAnterior, senhaCifrada);
        em.flush();
        return paraDominio(r, 0L);
    }

    @Override
    @Transactional
    public void excluir(Long idCliente, Long id) {
        ResponsavelEntity r = entidade(idCliente, id).orElseThrow();
        usuarioDoLogin(idCliente, r.getLogin()).ifPresent(u -> u.setStatus(Status.INATIVO));
        r.setLogin(null);
        r.setPassword(null);
        r.setRemovido(true);
        r.setDataRemovido(LocalDateTime.now());
    }

    /** Usuário web do responsável: o legado cria um com perfil RESPONSAVEL para o mesmo login. */
    private void atualizarUsuario(Long idCliente, ResponsavelEntity r, String loginAnterior, String senhaCifrada) {
        if (r.getLogin() == null || r.getLogin().isBlank()) {
            return;
        }
        UsuarioEntity u = usuarioDoLogin(idCliente, loginAnterior != null ? loginAnterior : r.getLogin())
                .or(() -> usuarioDoLogin(idCliente, r.getLogin()))
                .orElseGet(() -> {
                    UsuarioEntity novo = new UsuarioEntity();
                    novo.setCliente(em.getReference(ClienteEntity.class, idCliente));
                    novo.setPerfil(PerfilAcesso.RESPONSAVEL);
                    novo.setRemovido(false);
                    return novo;
                });
        u.setLogin(r.getLogin());
        u.setNome(r.getNome());
        u.setEmail(r.getEmail());
        u.setCpf(r.getCpf());
        u.setRg(r.getRg());
        u.setCelular(r.getCelular());
        u.setDataNascimento(r.getDataNascimento() == null ? null : r.getDataNascimento().atStartOfDay());
        u.setStatus(r.getStatus());
        if (senhaCifrada != null) {
            u.setSenha(senhaCifrada);
        } else if (u.getSenha() == null) {
            u.setSenha(r.getPassword());
        }
        if (u.getId() == null) {
            em.persist(u);
        }
    }

    private Optional<UsuarioEntity> usuarioDoLogin(Long idCliente, String login) {
        if (login == null || login.isBlank()) {
            return Optional.empty();
        }
        return em.createQuery("select u from UsuarioEntity u where u.cliente.id = :cliente and lower(u.login) = :login "
                        + "and u.perfil = :perfil and (u.removido = false or u.removido is null) order by u.id desc",
                        UsuarioEntity.class)
                .setParameter("cliente", idCliente)
                .setParameter("login", login.toLowerCase())
                .setParameter("perfil", PerfilAcesso.RESPONSAVEL)
                .setMaxResults(1)
                .getResultStream().findFirst();
    }

    private Optional<ResponsavelEntity> entidade(Long idCliente, Long id) {
        return em.createQuery("select r from ResponsavelEntity r where r.id = :id and r.cliente.id = :cliente" + ATIVO,
                        ResponsavelEntity.class)
                .setParameter("id", id)
                .setParameter("cliente", idCliente)
                .getResultStream().findFirst();
    }

    private static ResponsavelCadastro paraDominio(ResponsavelEntity r, long dependentes) {
        return new ResponsavelCadastro(r.getId(), r.getNome(), r.getEmail(), r.getCpf(), r.getRg(), r.getCelular(),
                r.getDataNascimento(), r.getDescricao(), r.getStatus(), r.getLogin(),
                r.getPassword() != null && !r.getPassword().isBlank(), dependentes);
    }
}
