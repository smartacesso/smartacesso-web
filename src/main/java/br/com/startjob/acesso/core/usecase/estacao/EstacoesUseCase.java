package br.com.startjob.acesso.core.usecase.estacao;

import br.com.startjob.acesso.core.domain.estacao.EstacaoCadastro;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.EstacaoCadastroGateway;
import br.com.startjob.acesso.core.gateway.PasswordGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Contas de máquina das estações, como o CadastroEstacaoController do legado: mesma política de senha,
 * login único entre estações e usuários do cliente, senha no formato do legado e uma única estação
 * principal por unidade. A estação baixa a configuração ao entrar (requestStationConfig).
 */
@Component
@RequiredArgsConstructor
public class EstacoesUseCase {

    /** Mesma regra do legado (CadastroEstacaoController.SENHA_PADRAO). */
    static final Pattern SENHA = Pattern.compile("^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])(?=.*[@$!%*?&])[A-Za-z0-9@$!%*?&]{8,}$");
    static final Set<String> MODOS = Set.of("auto", "true", "false");

    private final EstacaoCadastroGateway estacoes;
    private final PasswordGateway passwordGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public List<EstacaoCadastro> listar(String busca) {
        return estacoes.listar(cliente(WebPermissao.ESTACAO_VER), busca);
    }

    public EstacaoCadastro salvar(EstacaoCadastro d, String senha, String senhaHikivision) {
        Long cliente = cliente(WebPermissao.ESTACAO_EDITAR);
        String nome = limpar(d.nome());
        String login = limpar(d.login());
        if (nome == null) {
            throw new BusinessException("Informe o nome da máquina.");
        }
        if (login == null) {
            throw new BusinessException("Informe o login da máquina.");
        }
        if (d.id() != null && estacoes.buscar(cliente, d.id()).isEmpty()) {
            throw new BusinessException("Máquina não encontrada.");
        }
        if (estacoes.loginEmUso(cliente, login, d.id())) {
            throw new BusinessException("O login \"" + login + "\" já está em uso.");
        }
        String senhaLimpa = senha == null || senha.isEmpty() ? null : senha;
        if (d.id() == null && senhaLimpa == null) {
            throw new BusinessException("Informe a senha da máquina.");
        }
        if (senhaLimpa != null && !SENHA.matcher(senhaLimpa).matches()) {
            throw new BusinessException("Senha inválida. Use 8 ou mais caracteres com maiúscula, minúscula, número e um de @$!%*?&.");
        }
        String modo = limpar(d.principalMode()) == null ? "auto" : d.principalMode().trim();
        if (!MODOS.contains(modo)) {
            throw new BusinessException("Modo da estação inválido.");
        }
        EstacaoCadastro limpo = new EstacaoCadastro(d.id(), nome, login, d.status(), d.principalDaUnidade(), modo,
                limpar(d.topdataUrl()), limpar(d.hikivisionBaseUrl()), limpar(d.hikivisionUsername()),
                false, null, null);
        return estacoes.salvar(cliente, limpo, senhaLimpa == null ? null : passwordGateway.hash(senhaLimpa),
                senhaHikivision == null || senhaHikivision.isBlank() ? null : senhaHikivision.trim());
    }

    public void excluir(Long id) {
        Long cliente = cliente(WebPermissao.ESTACAO_EDITAR);
        if (estacoes.buscar(cliente, id).isEmpty()) {
            throw new BusinessException("Máquina não encontrada.");
        }
        estacoes.excluir(cliente, id);
    }

    /** Backup de equipamentos que a estação enviou; quem vê estações pode baixar. */
    public EstacaoCadastroGateway.BackupEquipamentos backupEquipamentos(Long id) {
        Long cliente = cliente(WebPermissao.ESTACAO_VER);
        return estacoes.backupEquipamentos(cliente, id)
                .orElseThrow(() -> new BusinessException("Máquina não encontrada."));
    }

    private static String limpar(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private Long cliente(WebPermissao permissao) {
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
