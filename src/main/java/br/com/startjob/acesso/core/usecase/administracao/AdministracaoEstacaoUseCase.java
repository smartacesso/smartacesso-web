package br.com.startjob.acesso.core.usecase.administracao;

import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.estacao.EstacaoCadastro;
import br.com.startjob.acesso.core.domain.parametro.AtualizarParametroInput;
import br.com.startjob.acesso.core.domain.parametro.Parametro;
import br.com.startjob.acesso.core.domain.parametro.SecaoParametroGrupo;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.domain.permissao.WebPermissaoLinha;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.EstacaoCadastroGateway;
import br.com.startjob.acesso.core.gateway.LocalGateway;
import br.com.startjob.acesso.core.gateway.ParametroGateway;
import br.com.startjob.acesso.core.gateway.PasswordGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import br.com.startjob.acesso.core.usecase.parametro.ConsultaParametrosUseCase;
import br.com.startjob.acesso.core.usecase.parametro.SalvarParametrosUseCase;
import br.com.startjob.acesso.core.usecase.permissao.SalvarMatrizPermissaoWebUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Usuários, estações, parâmetros e matriz de permissões pelo desktop da portaria (DesktopParidadeApi do
 * legado), com o cliente do JWT de estação; quem libera os menus é o Core. Depois de gravar, as estações
 * sincronizam na hora, como no legado. Usa os gateways das telas web.
 * <p>
 * Diferenças do legado, de propósito: registro de outro cliente não é alterado (o legado "transferia" o usuário
 * pelo id), senha nova segue a política da web e vai em PBKDF2, login não repete no cliente, e estação nova
 * precisa ser criada pela web (com login e senha da máquina): pelo desktop só se edita nome e status.
 */
@Component
@RequiredArgsConstructor
public class AdministracaoEstacaoUseCase {

    static final int LIMITE_LISTA = 1000;
    private static final Pattern SENHA = Pattern.compile(
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])(?=.*[@$!%*?&])[A-Za-z0-9@$!%*?&]{8,}$");

    private final UsuarioGateway usuarioGateway;
    private final PasswordGateway passwordGateway;
    private final EstacaoCadastroGateway estacaoGateway;
    private final ParametroGateway parametroGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final SalvarMatrizPermissaoWebUseCase salvarMatriz;
    private final DesktopSyncGateway desktopSyncGateway;
    private final LocalGateway localGateway;
    private final ConsultaParametrosUseCase consultaParametros;
    private final SalvarParametrosUseCase salvarParametros;

    public List<Usuario> usuarios(Long idCliente) {
        return usuarioGateway.buscarUsuarios(idCliente, null, null, PageRequest.of(0, LIMITE_LISTA)).getContent();
    }

    public void salvarUsuario(Long idCliente, Long id, String nome, String login, String email, String perfil,
                              String status, String senha) {
        if (nome == null || nome.isBlank() || login == null || login.isBlank()) {
            throw new BusinessException("Nome e login são obrigatórios.");
        }
        Usuario u;
        if (id == null) {
            u = new Usuario();
            u.setCliente(Cliente.builder().id(idCliente).build());
            u.setStatus(Status.ATIVO);
            if (senha == null || senha.isBlank()) {
                throw new BusinessException("Informe a senha do usuário.");
            }
        } else {
            u = usuarioGateway.findById(id)
                    .filter(x -> x.getCliente() != null && idCliente.equals(x.getCliente().getId()))
                    .orElseThrow(() -> new BusinessException("Usuário não encontrado."));
        }
        String loginLimpo = login.trim();
        boolean trocouLogin = !loginLimpo.equals(u.getLogin());
        if (trocouLogin && usuarioGateway.existsByLoginAndCliente(loginLimpo, idCliente)) {
            throw new BusinessException("Já existe um usuário com esse login.");
        }
        u.setNome(nome.trim());
        u.setLogin(loginLimpo);
        u.setEmail(email == null || email.isBlank() ? null : email.trim());
        try {
            if (perfil != null) {
                u.setPerfil(PerfilAcesso.valueOf(perfil));
            }
            if (status != null) {
                u.setStatus(Status.valueOf(status));
            }
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Perfil ou status inválido.");
        }
        if (senha != null && !senha.isBlank()) {
            if (!SENHA.matcher(senha).matches()) {
                throw new BusinessException("Senha inválida. Deve conter letras maiúsculas, minúsculas, números e "
                        + "caracteres especiais.");
            }
            u.setSenha(passwordGateway.hash(senha));
        }
        usuarioGateway.save(u);
        desktopSyncGateway.notificarSyncImediato(idCliente);
    }

    public List<EstacaoCadastro> estacoes(Long idCliente) {
        return estacaoGateway.listar(idCliente, null);
    }

    /** Pelo desktop só nome e status; login, senha e configuração continuam como estão. */
    public void salvarEstacao(Long idCliente, Long id, String nome, String status) {
        if (nome == null || nome.isBlank()) {
            throw new BusinessException("Nome é obrigatório.");
        }
        if (id == null) {
            throw new BusinessException("Cadastre a estação pela web, com o login e a senha da máquina.");
        }
        EstacaoCadastro e = estacaoGateway.buscar(idCliente, id)
                .orElseThrow(() -> new BusinessException("Estação não encontrada."));
        Status novo;
        try {
            novo = status == null ? e.status() : Status.valueOf(status);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("Status inválido.");
        }
        estacaoGateway.salvar(idCliente, new EstacaoCadastro(e.id(), nome.trim(), e.login(), novo,
                e.principalDaUnidade(), e.principalMode(), e.topdataUrl(), e.hikivisionBaseUrl(),
                e.hikivisionUsername(), e.temSenhaHikivision(), e.ultimoBatimento(), e.versaoCore()), null, null);
        desktopSyncGateway.notificarSyncImediato(idCliente);
    }

    public List<Parametro> parametros(Long idCliente) {
        return parametroGateway.findAllByCliente(idCliente);
    }

    /**
     * Pelo id (só se for do cliente) ou pelo nome: o parâmetro de mesmo nome do cliente é reaproveitado, não
     * duplicado.
     */
    public void salvarParametro(Long idCliente, Long id, String nome, String valor) {
        if (nome == null || nome.isBlank()) {
            throw new BusinessException("Nome é obrigatório.");
        }
        if (id != null && parametroGateway.findAllByCliente(idCliente).stream().noneMatch(p -> id.equals(p.getId()))) {
            throw new BusinessException("Parâmetro não encontrado.");
        }
        Map<String, String> valores = new LinkedHashMap<>();
        valores.put(nome.trim(), valor);
        parametroGateway.salvarParametrosCliente(idCliente, valores);
        desktopSyncGateway.notificarSyncImediato(idCliente);
    }

    /** Seções da tela de parâmetros (as mesmas da web) e os locais do cliente (uuid → nome) para os campos de local. */
    public record TelaParametros(List<SecaoParametroGrupo> secoes, Map<String, String> locais) {
    }

    public TelaParametros telaParametros(Long idCliente) {
        Map<String, String> locais = new LinkedHashMap<>();
        localGateway.listar(idCliente, null).stream()
                .filter(l -> l.uuid() != null && !l.uuid().isBlank())
                .forEach(l -> locais.put(l.uuid(), l.nome()));
        return new TelaParametros(consultaParametros.montarSecoesCliente(idCliente), locais);
    }

    /**
     * Grava os valores da tela de uma vez, com as validações da web. Como no legado, nome que a tela não mostra é
     * ignorado. Devolve quantos chegaram para gravar.
     */
    public int salvarTelaParametros(Long idCliente, Map<String, String> valores) {
        if (valores == null) {
            throw new BusinessException("Cliente e valores são obrigatórios.");
        }
        List<AtualizarParametroInput> entradas = new ArrayList<>();
        valores.forEach((nome, valor) -> {
            if (nome != null && ParametroCatalogo.porCodigoOuNome(nome) != null) {
                AtualizarParametroInput e = new AtualizarParametroInput();
                e.setCodigo(nome);
                e.setValor(valor == null ? "" : valor);
                entradas.add(e);
            }
        });
        salvarParametros.salvarNoCliente(idCliente, entradas);
        desktopSyncGateway.notificarSyncImediato(idCliente);
        return entradas.size();
    }

    public List<WebPermissaoLinha> matriz(Long idCliente) {
        return webPermissaoUseCase.montarLinhas(webPermissaoUseCase.carregarMatrizEfetiva(idCliente));
    }

    public void salvarMatriz(Long idCliente, List<WebPermissaoLinha> linhas) {
        if (linhas == null) {
            throw new BusinessException("Matriz é obrigatória.");
        }
        salvarMatriz.salvarNoCliente(idCliente, linhas);
        desktopSyncGateway.notificarSyncImediato(idCliente);
    }
}
