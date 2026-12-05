package br.com.startjob.acesso.core.domain.estacao;

import br.com.startjob.acesso.core.enumeration.Status;

import java.time.LocalDateTime;

/**
 * Conta de máquina da estação e a configuração que ela baixa ao entrar. Senhas nunca saem daqui.
 *
 * @param principalMode "auto", "true" (controla as catracas) ou "false" (só cadastro e consulta)
 * @param principalDaUnidade se é a TB_CLIENTE.ID_ESTACAO_PRINCIPAL
 * @param ultimoBatimento do TB_ESTACAO_SAUDE, quando a estação já mandou
 */
public record EstacaoCadastro(Long id, String nome, String login, Status status, boolean principalDaUnidade,
                              String principalMode, String topdataUrl, String hikivisionBaseUrl,
                              String hikivisionUsername, boolean temSenhaHikivision,
                              LocalDateTime ultimoBatimento, String versaoCore) {
}
