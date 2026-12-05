package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.login.EstacaoAutenticada;
import br.com.startjob.acesso.core.domain.login.LoginExtras;
import br.com.startjob.acesso.core.domain.usuario.Usuario;

import java.io.Serializable;
import java.util.Set;

/** Corpos do login das estações, nos campos do legado (EstacaoLoginTO e UsuarioEntity serializado). */
public final class LoginEstacaoDtos {

    private LoginEstacaoDtos() {
    }

    /** LoginCredentialsTO: {@code loginName} ou {@code login}. */
    public record Credenciais(String unidadeName, String loginName, String login, String passwd) {
        public String resolveLogin() {
            if (loginName != null && !loginName.trim().isEmpty()) {
                return loginName.trim();
            }
            return login != null && !login.trim().isEmpty() ? login.trim() : null;
        }
    }

    public record ClienteResumo(Long id, String nome, String email, String nomeUnidadeOrganizacional)
            implements Serializable {
    }

    public record ConfiguracoesDesktop(Long id, String backupDevices, String backupPreferences, String principalMode,
                                       String topdataUrl, String hikivisionBaseUrl, String hikivisionUsername,
                                       String hikivisionPassword) implements Serializable {
        static ConfiguracoesDesktop de(EstacaoAutenticada.Configuracao c) {
            return c == null ? null : new ConfiguracoesDesktop(c.id(), c.backupDevices(), c.backupPreferences(),
                    c.principalMode(), c.topdataUrl(), c.hikivisionBaseUrl(), c.hikivisionUsername(),
                    c.hikivisionPassword());
        }
    }

    /** EstacaoLoginTO do legado. */
    public record Estacao(Long id, String nome, String status, String login, String token,
                          ConfiguracoesDesktop configuracoesDesktop, Boolean acessaWeb, Boolean usuarioMa,
                          Boolean expedidora, String perfil, String tipo, ClienteResumo cliente,
                          Integer qtdePadraoDigitosCartao, String chaveIntegracaoComtele, Set<String> permissoes)
            implements Serializable {

        public static Estacao de(EstacaoAutenticada e, String token, LoginExtras extras) {
            return new Estacao(e.id(), e.nome(), e.status() != null ? e.status().name() : "ATIVO", e.login(), token,
                    ConfiguracoesDesktop.de(e.configuracao()), false, false, false, "OPERADOR", "ESTACAO",
                    e.clienteId() == null ? null
                            : new ClienteResumo(e.clienteId(), e.clienteNome(), e.clienteEmail(), e.unidade()),
                    extras.qtdePadraoDigitosCartao(), extras.chaveIntegracaoComtele(), null);
        }
    }

    public record ClienteUsuario(Long id, String nome, String email, String cnpj, String telefone, String celular,
                                 String contato, String status, String nomeUnidadeOrganizacional)
            implements Serializable {
    }

    /** Usuário do POST /login/do: os campos do UsuarioEntity que a estação lê, sem senha. */
    public record UsuarioLogin(Long id, String nome, String status, String login, String email, String cpf, String rg,
                               String telefone, String celular, String dataNascimento, String perfil, String token,
                               Boolean acessaWeb, Boolean usuarioMaster, Boolean expedidora, ClienteUsuario cliente,
                               Integer qtdePadraoDigitosCartao, String chaveIntegracaoComtele, Set<String> permissoes)
            implements Serializable {

        public static UsuarioLogin de(Usuario u, String token, LoginExtras extras) {
            Cliente c = u.getCliente();
            return new UsuarioLogin(u.getId(), u.getNome(), u.getStatus() != null ? u.getStatus().name() : null,
                    u.getLogin(), u.getEmail(), u.getCpf(), u.getRg(), u.getTelefone(), u.getCelular(),
                    u.getDataNascimento() != null ? u.getDataNascimento().toString() : null,
                    u.getPerfil() != null ? u.getPerfil().name() : "OPERADOR", token, u.getAcessaWeb(),
                    u.getUsuarioMaster(), u.getExpedidora(),
                    c == null ? null : new ClienteUsuario(c.getId(), c.getNome(), c.getEmail(), c.getCnpj(),
                            c.getTelefone(), c.getCelular(), c.getContato(),
                            c.getStatus() != null ? c.getStatus().name() : null, c.getNomeUnidadeOrganizacional()),
                    extras.qtdePadraoDigitosCartao(), extras.chaveIntegracaoComtele(),
                    extras.permissoes() == null ? null : Set.copyOf(extras.permissoes()));
        }
    }
}
