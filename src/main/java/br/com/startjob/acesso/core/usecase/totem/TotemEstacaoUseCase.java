package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.totem.CadastroTotemInput;
import br.com.startjob.acesso.core.domain.totem.ResultadoCadastroTotem;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Totem e aprovações operados pelo desktop da portaria (DesktopModulosApi do legado): o cliente vem do JWT de
 * estação e quem libera os menus é o Core. Aprovar e recusar usam o mesmo processamento das telas web.
 */
@Component
@RequiredArgsConstructor
public class TotemEstacaoUseCase {

    static final int LIMITE_LISTA = 1000;

    private final CadastroExternoGateway cadastroExternoGateway;
    private final UsuarioGateway usuarioGateway;
    private final ProcessarAprovacaoTotemUseCase processarAprovacao;
    private final ProcessarRecusaTotemUseCase processarRecusa;
    private final CadastrarVisitanteTotemUseCase cadastrarVisitante;

    /** Solicitações do totem aguardando a empresa visitada, com a foto. */
    public List<CadastroExterno> pendentes(Long idCliente) {
        return cadastroExternoGateway.findTotemPendentesByCliente(idCliente, PageRequest.of(0, LIMITE_LISTA)).getContent();
    }

    public long contarPendentes(Long idCliente) {
        return cadastroExternoGateway.countTotemPendentesByCliente(idCliente);
    }

    /** Grava o visitante e manda a face; se a face falhar, a solicitação continua pendente (PENDENTE_FACIAL). */
    public ResultadoDecisaoTotem aprovar(Long idCliente, Long idSolicitacao, Long idOperador) {
        return processarAprovacao.execute(pendente(idCliente, idSolicitacao), operador(idCliente, idOperador));
    }

    public ResultadoDecisaoTotem recusar(Long idCliente, Long idSolicitacao, String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new BusinessException("Informe o motivo da recusa.");
        }
        return processarRecusa.execute(pendente(idCliente, idSolicitacao), motivo);
    }

    /** Autoatendimento no totem do desktop: cadastra na hora ou pede aprovação à empresa visitada. */
    public ResultadoCadastroTotem autoatendimento(Long idCliente, Long idOperador, CadastroTotemInput input) {
        return cadastrarVisitante.executeNaEstacao(idCliente, idOperador, input);
    }

    private CadastroExterno pendente(Long idCliente, Long idSolicitacao) {
        if (idSolicitacao == null) {
            throw new BusinessException("Cliente e id são obrigatórios.");
        }
        return cadastroExternoGateway.findTotemByIdAndCliente(idSolicitacao, idCliente)
                .filter(s -> StatusCadastroExterno.AGUARDANDO_APROVACAO.equals(s.getStatusCadastroExterno()))
                .orElseThrow(() -> new BusinessException("Solicitação não encontrada ou já decidida."));
    }

    private Usuario operador(Long idCliente, Long idOperador) {
        if (idOperador == null) {
            return null;
        }
        return usuarioGateway.findById(idOperador)
                .filter(u -> u.getCliente() != null && idCliente.equals(u.getCliente().getId()))
                .orElse(null);
    }
}
