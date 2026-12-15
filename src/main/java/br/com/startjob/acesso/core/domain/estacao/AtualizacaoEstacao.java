package br.com.startjob.acesso.core.domain.estacao;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Instalador da estação (desktop, Core e TopData) publicado na web para a atualização automática.
 *
 * @param alcance  TODAS as estações do cliente ou só as SELECIONADAS (piloto)
 * @param estacoes ids das estações quando o alcance é SELECIONADAS
 * @param reverter também vale para estação numa versão mais nova (voltar versão); sem isso, só atualiza para cima
 */
public record AtualizacaoEstacao(
        String versao,
        String arquivo,
        String sha256,
        long tamanho,
        LocalDateTime publicadoEm,
        String publicadoPor,
        Alcance alcance,
        List<Long> estacoes,
        boolean reverter
) {

    public enum Alcance { TODAS, SELECIONADAS }

    /** Se a estação com esta versão instalada deve instalar a publicada. */
    public boolean deveInstalar(String versaoInstalada) {
        int c = VersaoPacote.comparar(versaoInstalada, versao);
        return reverter ? c != 0 : c < 0;
    }

    public boolean valePara(Long estacaoId) {
        return alcance == Alcance.TODAS || (estacoes != null && estacaoId != null && estacoes.contains(estacaoId));
    }
}
