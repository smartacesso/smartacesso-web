package br.com.startjob.acesso.core.usecase.responsavel;

import br.com.startjob.acesso.core.domain.responsavel.ResponsavelCadastro;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.PasswordGateway;
import br.com.startjob.acesso.core.gateway.ResponsavelCadastroGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Cadastro de responsáveis, como o CadastroResponsavelController do legado: ver exige
 * WEB_PEDESTRE_VER e editar WEB_PEDESTRE_EDITAR; login único; senha cifrada no formato do legado.
 */
@Component
@RequiredArgsConstructor
public class ResponsaveisUseCase {

    static final int MIN_SENHA = 6;

    private final ResponsavelCadastroGateway responsaveis;
    private final PasswordGateway passwordGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public List<ResponsavelCadastro> listar(String busca) {
        return responsaveis.listar(cliente(WebPermissao.PEDESTRE_VER), busca);
    }

    public ResponsavelCadastro buscar(Long id) {
        return responsaveis.buscar(cliente(WebPermissao.PEDESTRE_VER), id)
                .orElseThrow(() -> new BusinessException("Responsável não encontrado."));
    }

    public ResponsavelCadastro salvar(ResponsavelCadastro dados, String senha) {
        return salvarNoCliente(cliente(WebPermissao.PEDESTRE_EDITAR), dados, senha);
    }

    /**
     * Mesmas validações, sem a permissão web: para o desktop da portaria, com o cliente do JWT de estação
     * (responsaveis do legado). Quem libera o menu no desktop é o Core.
     */
    public ResponsavelCadastro salvarNoCliente(Long cliente, ResponsavelCadastro dados, String senha) {
        String nome = limpar(dados.nome());
        if (nome == null) {
            throw new BusinessException("Informe o nome do responsável.");
        }
        if (dados.id() != null && responsaveis.buscar(cliente, dados.id()).isEmpty()) {
            throw new BusinessException("Responsável não encontrado.");
        }
        String login = limpar(dados.login());
        String senhaLimpa = senha == null || senha.isBlank() ? null : senha;
        if (login != null && responsaveis.loginEmUso(cliente, login, dados.id())) {
            throw new BusinessException("O login \"" + login + "\" já está em uso.");
        }
        boolean novoComLogin = login != null && (dados.id() == null
                || responsaveis.buscar(cliente, dados.id()).map(r -> !r.temSenha()).orElse(true));
        if (novoComLogin && senhaLimpa == null) {
            throw new BusinessException("Informe a senha do login.");
        }
        if (senhaLimpa != null && senhaLimpa.length() < MIN_SENHA) {
            throw new BusinessException("A senha precisa ter pelo menos " + MIN_SENHA + " caracteres.");
        }
        String cpf = dados.cpf() == null ? null : dados.cpf().replaceAll("\\D", "");
        ResponsavelCadastro limpo = new ResponsavelCadastro(dados.id(), nome, limpar(dados.email()),
                cpf == null || cpf.isEmpty() ? null : cpf, limpar(dados.rg()), limpar(dados.celular()),
                dados.dataNascimento(), limpar(dados.descricao()), dados.status(), login, false, 0);
        return responsaveis.salvar(cliente, limpo, senhaLimpa == null ? null : passwordGateway.hash(senhaLimpa));
    }

    public void excluir(Long id) {
        Long cliente = cliente(WebPermissao.PEDESTRE_EDITAR);
        if (responsaveis.buscar(cliente, id).isEmpty()) {
            throw new BusinessException("Responsável não encontrado.");
        }
        responsaveis.excluir(cliente, id);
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
