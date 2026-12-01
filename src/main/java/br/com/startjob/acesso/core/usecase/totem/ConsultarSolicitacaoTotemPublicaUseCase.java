package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Component
public class ConsultarSolicitacaoTotemPublicaUseCase {

    public static final String MSG_LINK_EXPIRADO_OU_DECIDIDO = "Link expirado ou solicitação já decidida.";

    private final CadastroExternoGateway cadastroExternoGateway;

    @Transactional(readOnly = true)
    public CadastroExterno execute(Long idCliente, Long token) {
        if (idCliente == null || !isTokenAprovacaoValido(token)) {
            throw new BusinessException(MSG_LINK_EXPIRADO_OU_DECIDIDO);
        }

        return cadastroExternoGateway.findTotemPendenteByClienteAndToken(idCliente, token)
                .orElseThrow(() -> new BusinessException(MSG_LINK_EXPIRADO_OU_DECIDIDO));
    }

    public static boolean isTokenAprovacaoValido(Long token) {
        return token != null && token >= System.currentTimeMillis();
    }
}
