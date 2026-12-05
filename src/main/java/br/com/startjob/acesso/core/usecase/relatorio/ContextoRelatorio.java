package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Set;

/** Cliente do usuário logado e as permissões web dele, para painel e relatórios. */
@Component
@RequiredArgsConstructor
public class ContextoRelatorio {

    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public record Contexto(Long idCliente, Set<String> permissoes) {
        public boolean tem(WebPermissao permissao) {
            return permissoes.contains(permissao.getCodigo());
        }
    }

    /** Exige ao menos uma das permissões. */
    public Contexto exigir(WebPermissao... qualquerUma) {
        Usuario usuario = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        if (usuario.getCliente() == null || usuario.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuario);
        boolean pode = Arrays.stream(qualquerUma).anyMatch(p -> permissoes.contains(p.getCodigo()));
        if (!pode) {
            throw new BusinessException("Você não possui permissão para ver este relatório.");
        }
        return new Contexto(usuario.getCliente().getId(), permissoes);
    }
}
