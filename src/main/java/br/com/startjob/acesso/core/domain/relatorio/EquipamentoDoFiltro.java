package br.com.startjob.acesso.core.domain.relatorio;

import java.time.LocalDateTime;

/**
 * Opção do filtro de equipamento: o código gravado nos acessos (valor do filtro), o nome dado na estação e se
 * ainda está em uso (informado por alguma estação ou com passagem nos últimos 30 dias).
 */
public record EquipamentoDoFiltro(String codigo, String nome, boolean atual, LocalDateTime ultimoAcesso) {
}
