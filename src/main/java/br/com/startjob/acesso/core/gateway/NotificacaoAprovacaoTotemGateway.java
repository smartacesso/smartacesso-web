package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;

/**
 * Ponto de extensão para envio do link de aprovação de visitante do totem à empresa visitada
 * (ex.: futura integração com WhatsApp/e-mail).
 */
public interface NotificacaoAprovacaoTotemGateway {

    void enviarLinkAprovacao(CadastroExterno solicitacao, String urlPublica, String telefoneDestino);
}
