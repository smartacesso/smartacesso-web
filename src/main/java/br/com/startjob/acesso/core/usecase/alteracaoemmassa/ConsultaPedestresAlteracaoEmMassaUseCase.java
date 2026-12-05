package br.com.startjob.acesso.core.usecase.alteracaoemmassa;

import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;
import br.com.startjob.acesso.core.domain.pedestre.PedestreResumo;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Consulta paginada de pedestres elegíveis para alteração em massa (apenas {@code TipoPedestre.PEDESTRE},
 * ativos, pertencentes ao cliente logado, já trazendo o nome da regra ativa sem N+1).
 */
@RequiredArgsConstructor
@Component
public class ConsultaPedestresAlteracaoEmMassaUseCase {

    private final PedestreGateway pedestreGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public Page<PedestreResumo> execute(PedestreFiltro filtro, Pageable pageable) {
        Usuario usuarioLogado = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));

        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado);
        if (!permissoes.contains(WebPermissao.ALTERACAO_MASSA_VER.getCodigo())
                && !permissoes.contains(WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo())) {
            throw new BusinessException("Você não possui permissão para consultar alterações em massa.");
        }

        if (usuarioLogado.getCliente() == null || usuarioLogado.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }

        PedestreFiltro filtroNormalizado = AlteracaoEmMassaHelper.normalizarFiltroPedestre(filtro);

        return pedestreGateway.buscarPedestres(
                usuarioLogado.getCliente().getId(),
                filtroNormalizado,
                pageable
        );
    }
}
