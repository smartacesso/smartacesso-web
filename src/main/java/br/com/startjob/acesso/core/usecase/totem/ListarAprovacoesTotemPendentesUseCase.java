package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@RequiredArgsConstructor
@Component
public class ListarAprovacoesTotemPendentesUseCase {

    public static final String CPF_MASCARADO = "XXX.XXX.XXX-XX";

    private final CadastroExternoGateway cadastroExternoGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    @Transactional(readOnly = true)
    public Page<CadastroExterno> execute(Pageable pageable) {
        Usuario usuarioLogado = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));

        if (usuarioLogado.getCliente() == null || usuarioLogado.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }

        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado);
        if (!permissoes.contains(WebPermissao.APROVACAO_TOTEM_VER.getCodigo())) {
            throw new BusinessException("Você não possui permissão para visualizar aprovações pendentes do totem.");
        }

        boolean podeVerDadosSensiveis = permissoes.contains(WebPermissao.PEDESTRE_DADOS_SENSIVEIS_VER.getCodigo());

        Page<CadastroExterno> pendentes = cadastroExternoGateway.findTotemPendentesByCliente(
                usuarioLogado.getCliente().getId(),
                pageable
        );

        if (!podeVerDadosSensiveis) {
            pendentes.forEach(item -> {
                if (item != null && item.getCpfVisitante() != null && !item.getCpfVisitante().isBlank()) {
                    item.setCpfVisitante(CPF_MASCARADO);
                }
            });
        }

        return pendentes;
    }
}
