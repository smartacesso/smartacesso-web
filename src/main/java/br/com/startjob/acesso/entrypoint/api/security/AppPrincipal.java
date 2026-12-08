package br.com.startjob.acesso.entrypoint.api.security;

/**
 * Quem chama /restful-services/app com o token do app mobile (typ=app sem audiência web), como o
 * AppAuthContext do legado.
 *
 * @param pedestreId sub do token: o pedestre logado no app
 * @param clienteId  cliente da organização do token
 * @param perfil     COMUM, RESPONSAVEL ou GERENCIAL
 */
public record AppPrincipal(Long pedestreId, Long clienteId, String perfil) {

    public boolean gerencial() {
        return "GERENCIAL".equals(perfil);
    }
}
