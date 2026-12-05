package br.com.startjob.acesso.core.usecase.cliente;

import br.com.startjob.acesso.core.domain.cliente.ClienteAdmin;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.ClienteAdminGateway;
import br.com.startjob.acesso.core.gateway.PasswordGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Gestão de clientes da plataforma, como o CadastroClienteController do legado.
 *
 * <p>Só para a administração da plataforma: além da permissão WEB_ADMIN_CLIENTES_*, a pessoa precisa
 * estar numa unidade mestre ou entrar com o login admingeral (mesma regra do MenuController do legado).
 * Sem isso o administrador de qualquer condomínio veria e alteraria todos os clientes.
 */
@Component
@RequiredArgsConstructor
public class GestaoClientesUseCase {

    static final Set<String> UNIDADES_MESTRE = Set.of("smartponto", "startjob", "fiemg");
    static final String LOGIN_MESTRE = "admingeral";
    static final int MIN_SENHA = 6;

    private final ClienteAdminGateway clientes;
    private final PasswordGateway passwordGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public List<ClienteAdmin> listar(String busca) {
        exigir(WebPermissao.ADMIN_CLIENTES_VER);
        return clientes.listar(busca);
    }

    public ClienteAdmin buscar(Long id) {
        exigir(WebPermissao.ADMIN_CLIENTES_VER);
        return clientes.buscar(id).orElseThrow(() -> new BusinessException("Cliente não encontrado."));
    }

    /**
     * @param login e senha do administrador da unidade: obrigatórios na criação; na edição, quando
     *              informados, trocam o login e a senha do administrador
     */
    @Transactional
    public ClienteAdmin salvar(ClienteAdmin d, String login, String senha) {
        exigir(WebPermissao.ADMIN_CLIENTES_EDITAR);
        String nome = limpar(d.nome());
        String unidade = limpar(d.unidade());
        if (nome == null) {
            throw new BusinessException("Informe o nome do cliente.");
        }
        if (unidade == null) {
            throw new BusinessException("Informe a unidade organizacional (o código usado no login).");
        }
        if (unidade.contains(" ")) {
            throw new BusinessException("A unidade organizacional não pode ter espaços.");
        }
        if (d.id() != null && clientes.buscar(d.id()).isEmpty()) {
            throw new BusinessException("Cliente não encontrado.");
        }
        if (clientes.unidadeEmUso(unidade, d.id())) {
            throw new BusinessException("A unidade \"" + unidade + "\" já existe.");
        }
        String email = limpar(d.email());
        if (email != null && clientes.emailEmUso(email, d.id())) {
            throw new BusinessException("O e-mail já está em uso por outro cliente.");
        }
        if (d.planos() == null || d.planos().isEmpty()) {
            throw new BusinessException("Adicione ao menos um plano.");
        }
        for (ClienteAdmin.Plano p : d.planos()) {
            if (limpar(p.nome()) == null) {
                throw new BusinessException("Informe o nome de cada plano.");
            }
            if (p.diaVencimento() != null && (p.diaVencimento() < 1 || p.diaVencimento() > 31)) {
                throw new BusinessException("O dia de vencimento deve estar entre 1 e 31.");
            }
            if (p.inicio() != null && p.fim() != null && p.fim().isBefore(p.inicio())) {
                throw new BusinessException("O fim do plano não pode ser antes do início.");
            }
        }
        String loginLimpo = limpar(login);
        boolean definirAdmin = loginLimpo != null || (senha != null && !senha.isBlank());
        if (d.id() == null && !definirAdmin) {
            throw new BusinessException("Informe o login e a senha do administrador da unidade.");
        }
        if (definirAdmin) {
            if (loginLimpo == null || senha == null || senha.length() < MIN_SENHA) {
                throw new BusinessException("Informe o login e uma senha com pelo menos " + MIN_SENHA + " caracteres.");
            }
        }
        ClienteAdmin salvo = clientes.salvar(new ClienteAdmin(d.id(), nome, unidade, limpar(d.cnpj()), email,
                limpar(d.telefone()), limpar(d.celular()), limpar(d.contato()), d.status(), d.planos(), null, 0));
        if (definirAdmin) {
            boolean mesmoLogin = loginLimpo.equalsIgnoreCase(salvo.loginAdministrador());
            if (!mesmoLogin && clientes.loginEmUso(salvo.id(), loginLimpo)) {
                throw new BusinessException("O login \"" + loginLimpo + "\" já está em uso nesta unidade.");
            }
            clientes.definirAdministrador(salvo.id(), loginLimpo, passwordGateway.hash(senha));
        }
        return clientes.buscar(salvo.id()).orElse(salvo);
    }

    public void excluir(Long id) {
        Long proprio = exigir(WebPermissao.ADMIN_CLIENTES_EDITAR);
        if (id.equals(proprio)) {
            throw new BusinessException("Não é possível excluir o cliente em que você está logado.");
        }
        if (clientes.buscar(id).isEmpty()) {
            throw new BusinessException("Cliente não encontrado.");
        }
        clientes.excluir(id);
    }

    /** @return id do cliente de quem está logado */
    private Long exigir(WebPermissao permissao) {
        Usuario usuario = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        if (usuario.getCliente() == null || usuario.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        boolean permissaoOk = webPermissaoUseCase.resolverPermissoesWeb(usuario).contains(permissao.getCodigo());
        String unidade = clientes.unidadeDoCliente(usuario.getCliente().getId()).orElse("");
        if (!permissaoOk || !administraPlataforma(unidade, usuario.getLogin())) {
            throw new BusinessException("Você não possui permissão para gerenciar clientes.");
        }
        return usuario.getCliente().getId();
    }

    /** Unidade mestre ou login admingeral: quem administra a plataforma (MenuController do legado). */
    public static boolean administraPlataforma(String unidade, String login) {
        return (unidade != null && UNIDADES_MESTRE.contains(unidade.trim().toLowerCase(Locale.ROOT)))
                || LOGIN_MESTRE.equalsIgnoreCase(login);
    }

    private static String limpar(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
