package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

@RequiredArgsConstructor
@Component
public class AprovarSolicitacaoTotemUseCase {

    private final CadastroExternoGateway cadastroExternoGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final ProcessarAprovacaoTotemUseCase processarAprovacaoTotemUseCase;

    public ResultadoDecisaoTotem execute(Long idSolicitacao) {
        Usuario usuarioLogado = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));

        if (usuarioLogado.getCliente() == null || usuarioLogado.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }

        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado);
        if (!permissoes.contains(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo())) {
            throw new BusinessException("Você não possui permissão para aprovar solicitações do totem.");
        }

        if (idSolicitacao == null) {
            throw new BusinessException("Solicitação não encontrada ou já decidida.");
        }

        Long idCliente = usuarioLogado.getCliente().getId();
        CadastroExterno solicitacao = cadastroExternoGateway.findTotemByIdAndCliente(idSolicitacao, idCliente)
                .orElseThrow(() -> new BusinessException("Solicitação não encontrada ou já decidida."));

        if (!StatusCadastroExterno.AGUARDANDO_APROVACAO.equals(solicitacao.getStatusCadastroExterno())) {
            throw new BusinessException("Solicitação não encontrada ou já decidida.");
        }

        return processarAprovacaoTotemUseCase.execute(solicitacao, usuarioLogado);
    }
}
