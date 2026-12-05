package br.com.startjob.acesso.core.domain.login;

import br.com.startjob.acesso.core.enumeration.Status;

/**
 * Estação com o necessário para o login dela (EstacaoEntity.findByLogin / findByIdComConfiguracoes do legado).
 * {@code senha} é o hash gravado e nunca sai na resposta.
 */
public record EstacaoAutenticada(Long id, String nome, Status status, String login, String senha, boolean removida,
                                 Long clienteId, String clienteNome, String clienteEmail, String unidade,
                                 Configuracao configuracao) {

    /** TB_CONFIGURACAO_DESKTOP da estação. A senha ISAPI vai para a estação, como no legado. */
    public record Configuracao(Long id, String backupDevices, String backupPreferences, String principalMode,
                               String topdataUrl, String hikivisionBaseUrl, String hikivisionUsername,
                               String hikivisionPassword) {
    }
}
