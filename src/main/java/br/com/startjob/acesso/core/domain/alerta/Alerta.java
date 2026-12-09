package br.com.startjob.acesso.core.domain.alerta;

/**
 * Algo que precisa de atenção na web, com a tela que resolve.
 *
 * @param tipo       ESTACAO, RELOGIO, CADASTRO_ERRO, APROVACAO_TOTEM, APROVACAO_LOGIN_APP ou PERMANENCIA
 * @param severidade ALTA (portaria afetada) ou MEDIA (olhar quando der)
 * @param link       rota do front (ex.: /relatorios/saude)
 */
public record Alerta(String tipo, String severidade, String titulo, String detalhe, String link, long quantidade) {
}
