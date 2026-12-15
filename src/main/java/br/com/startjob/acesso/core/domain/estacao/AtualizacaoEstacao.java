package br.com.startjob.acesso.core.domain.estacao;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Instalador da estação (desktop, Core e TopData) publicado na web para a atualização automática.
 *
 * @param alcance  TODAS as estações do cliente ou só as SELECIONADAS (piloto)
 * @param estacoes ids das estações quando o alcance é SELECIONADAS
 */
public record AtualizacaoEstacao(
        String versao,
        String arquivo,
        String sha256,
        long tamanho,
        LocalDateTime publicadoEm,
        String publicadoPor,
        Alcance alcance,
        List<Long> estacoes
) {

    public enum Alcance { TODAS, SELECIONADAS }

    public boolean valePara(Long estacaoId) {
        return alcance == Alcance.TODAS || (estacoes != null && estacaoId != null && estacoes.contains(estacaoId));
    }
}
