package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.gateway.NotificacaoAprovacaoTotemGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Implementação stub de notificação de aprovação do totem (espelha NotificacaoAprovacaoTotemService do legado).
 * Ponto de extensão para integração futura com mensageria (ex.: WhatsApp/e-mail).
 */
@Slf4j
@Component
public class NotificacaoAprovacaoTotemGatewayImpl implements NotificacaoAprovacaoTotemGateway {

    @Override
    public void enviarLinkAprovacao(CadastroExterno solicitacao, String urlPublica, String telefoneDestino) {
        log.info("[stub] Notificação aprovação totem: cadastro={}, url={}, telefone={}",
                solicitacao != null ? solicitacao.getId() : null,
                urlPublica,
                telefoneDestino);
    }
}
