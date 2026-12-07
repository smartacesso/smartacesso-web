package br.com.startjob.acesso.core.domain.rhid;

/** Campos que o desktop altera. Senha vazia mantém a gravada. */
public record SalvarConfiguracaoRhid(Long id, String email, String senha, String dominio, String urlBase,
                                     Integer intervaloMinutos, Boolean exportacaoAutomatica) {
}
