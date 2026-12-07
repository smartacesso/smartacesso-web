package br.com.startjob.acesso.core.domain.rhid;

/** O que o desktop vê da configuração RHID do cliente (sem senhas). */
public record ConfiguracaoRhidResumo(Long id, String email, String dominio, String urlBase, Integer intervaloMinutos,
                                     boolean exportacaoAutomatica) {
}
