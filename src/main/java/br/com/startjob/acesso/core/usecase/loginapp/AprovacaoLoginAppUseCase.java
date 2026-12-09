package br.com.startjob.acesso.core.usecase.loginapp;

import br.com.startjob.acesso.core.usecase.email.NotificacaoEmailUseCase;
import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.LoginAppGateway;
import br.com.startjob.acesso.core.gateway.LoginAppGateway.PessoaSugerida;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Solicitações de login do aplicativo (TB_CADASTRO_EXTERNO, tipo APP_LOGIN), como no
 * AppLoginAprovacaoService do legado: quem aprova escolhe a pessoa que recebe o login e o perfil.
 * A senha vem cifrada do aplicativo e é copiada como está; depois da decisão ela sai da solicitação.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AprovacaoLoginAppUseCase {

    private final CadastroExternoGateway cadastros;
    private final LoginAppGateway loginApp;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final NotificacaoEmailUseCase emails;

    /** Solicitação pendente, com a pessoa já vinculada ou a sugerida pelo e-mail. */
    public record Solicitacao(Long id, String nome, String email, String login, LocalDateTime pedidoEm,
                              PessoaSugerida sugestao, String documento) {
    }

    public Page<Solicitacao> pendentes(Pageable pageable) {
        return pendentesNoCliente(exigir(WebPermissao.APROVACAO_LOGIN_APP_VER), pageable);
    }

    /** Sem a permissão web: para o desktop da portaria, com o cliente do JWT de estação. */
    public Page<Solicitacao> pendentesNoCliente(Long cliente, Pageable pageable) {
        return cadastros.findPendentesByClienteAndTipo(cliente, TipoCadastroExterno.APP_LOGIN, pageable)
                .map(c -> new Solicitacao(c.getId(), c.getNomeVisitante(), c.getEmailApp(), c.getLoginApp(),
                        c.getDataCriacao(), sugestao(cliente, c), c.getCpfVisitante()));
    }

    public long contarPendentes() {
        return contarNoCliente(exigir(WebPermissao.APROVACAO_LOGIN_APP_VER));
    }

    public long contarNoCliente(Long cliente) {
        return cadastros.countPendentesByClienteAndTipo(cliente, TipoCadastroExterno.APP_LOGIN);
    }

    @Transactional
    public void aprovar(Long id, Long idPedestre, PerfilAcessoApp perfil) {
        aprovarNoCliente(exigir(WebPermissao.APROVACAO_LOGIN_APP_EDITAR), id, idPedestre, perfil);
    }

    @Transactional
    public void aprovarNoCliente(Long cliente, Long id, Long idPedestre, PerfilAcessoApp perfil) {
        CadastroExterno sol = pendente(id, cliente);
        if (idPedestre == null) {
            throw new BusinessException("Escolha o cadastro que vai receber o login.");
        }
        if (!loginApp.pertenceAoCliente(idPedestre, cliente)) {
            throw new BusinessException("O cadastro escolhido não pertence a esta organização.");
        }
        String login = sol.getLoginApp();
        if (login == null || login.isBlank()) {
            throw new BusinessException("A solicitação não tem login.");
        }
        loginApp.idPorLogin(login).filter(outro -> !outro.equals(idPedestre)).ifPresent(outro -> {
            throw new BusinessException("O login \"" + login + "\" já está em uso.");
        });

        loginApp.vincular(idPedestre, login, sol.getSenhaApp(),
                perfil != null ? perfil : PerfilAcessoApp.RESPONSAVEL, sol.getEmailApp());
        sol.setPedestre(Pedestre.builder().id(idPedestre).build());
        sol.setStatusCadastroExterno(StatusCadastroExterno.APROVADO);
        sol.setDataDecisao(LocalDateTime.now());
        sol.setSenhaApp(null);
        cadastros.save(sol);
        log.info("Login do app aprovado: solicitacao={} pedestre={} cliente={}", id, idPedestre, cliente);
        emails.loginAppAprovado(idPedestre, sol.getEmailApp(), login);
    }

    @Transactional
    public void recusar(Long id, String motivo) {
        recusarNoCliente(exigir(WebPermissao.APROVACAO_LOGIN_APP_EDITAR), id, motivo);
    }

    @Transactional
    public void recusarNoCliente(Long cliente, Long id, String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new BusinessException("Informe o motivo da recusa.");
        }
        CadastroExterno sol = pendente(id, cliente);
        String m = motivo.trim();
        sol.setStatusCadastroExterno(StatusCadastroExterno.RECUSADO);
        sol.setMotivoRecusa(m.length() > 500 ? m.substring(0, 500) : m);
        sol.setDataDecisao(LocalDateTime.now());
        sol.setSenhaApp(null);
        cadastros.save(sol);
    }

    private PessoaSugerida sugestao(Long cliente, CadastroExterno c) {
        if (c.getPedestre() != null && c.getPedestre().getId() != null) {
            return new PessoaSugerida(c.getPedestre().getId(), c.getPedestre().getNome(), c.getPedestre().getMatricula());
        }
        if (c.getEmailApp() == null || c.getEmailApp().isBlank()) {
            return null;
        }
        return loginApp.sugerirPorEmail(cliente, c.getEmailApp()).orElse(null);
    }

    private CadastroExterno pendente(Long id, Long cliente) {
        CadastroExterno sol = cadastros.findByIdAndClienteAndTipo(id, cliente, TipoCadastroExterno.APP_LOGIN)
                .orElseThrow(() -> new BusinessException("Solicitação não encontrada."));
        if (sol.getStatusCadastroExterno() != StatusCadastroExterno.AGUARDANDO_APROVACAO) {
            throw new BusinessException("Esta solicitação já foi decidida.");
        }
        return sol;
    }

    private Long exigir(WebPermissao permissao) {
        Usuario usuario = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        if (usuario.getCliente() == null || usuario.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        if (!webPermissaoUseCase.resolverPermissoesWeb(usuario).contains(permissao.getCodigo())) {
            throw new BusinessException("Você não possui permissão para esta ação.");
        }
        return usuario.getCliente().getId();
    }
}
