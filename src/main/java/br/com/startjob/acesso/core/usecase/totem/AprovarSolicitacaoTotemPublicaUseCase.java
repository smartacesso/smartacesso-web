package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
public class AprovarSolicitacaoTotemPublicaUseCase {

    private final CadastroExternoGateway cadastroExternoGateway;
    private final ProcessarAprovacaoTotemUseCase processarAprovacaoTotemUseCase;

    public ResultadoDecisaoTotem execute(Long idCliente, Long token) {
        if (idCliente == null || !ConsultarSolicitacaoTotemPublicaUseCase.isTokenAprovacaoValido(token)) {
            throw new BusinessException(ConsultarSolicitacaoTotemPublicaUseCase.MSG_LINK_EXPIRADO_OU_DECIDIDO);
        }

        CadastroExterno solicitacao = cadastroExternoGateway.findTotemPendenteByClienteAndToken(idCliente, token)
                .orElseThrow(() -> new BusinessException(ConsultarSolicitacaoTotemPublicaUseCase.MSG_LINK_EXPIRADO_OU_DECIDIDO));

        return processarAprovacaoTotemUseCase.execute(solicitacao, null);
    }
}
