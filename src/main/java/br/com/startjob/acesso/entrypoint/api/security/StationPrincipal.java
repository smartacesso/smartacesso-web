package br.com.startjob.acesso.entrypoint.api.security;

/**
 * Quem chama a API da estação (/access, /facial, /photo), tirado do JWT de estação.
 *
 * @param usuarioOuEstacaoId sub do token: id da estação (login de estação) ou do usuário (POST /login/do)
 * @param estacaoId          claim estacaoId, só no token de login de estação
 */
public record StationPrincipal(Long clienteId, Long usuarioOuEstacaoId, Long estacaoId) {
}
