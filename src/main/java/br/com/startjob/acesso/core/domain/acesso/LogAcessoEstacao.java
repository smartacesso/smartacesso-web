package br.com.startjob.acesso.core.domain.acesso;

import java.time.LocalDateTime;

/**
 * Um acesso que a estação sobe em /access/registerlog (item do JSON do legado: accessDate, status,
 * direction, equipament...). {@code idPedestreInformado} pode ser um id provisório da estação (epoch ms),
 * que não existe na web.
 */
public record LogAcessoEstacao(
        Long idPedestreInformado,
        String pedestreUniqueId,
        LocalDateTime data,
        String tipo,
        String local,
        String razao,
        String sentido,
        String equipamento,
        Boolean bloquearSaida,
        String cartaoAcessoRecebido,
        Long origemUsuarioId
) {

    public static final String INDEFINIDO = "INDEFINIDO";

    public boolean indefinido() {
        return INDEFINIDO.equalsIgnoreCase(tipo);
    }

    /** O que a gravação fez com o log: gravou, atualizou um existente (giro do NÃO GIROU) ou ignorou o reenvio. */
    public enum Situacao { GRAVADO, ATUALIZADO, IGNORADO }

    /** Resultado de um log, para o push e o fan-out depois do commit. */
    public record Resultado(LogAcessoEstacao log, Situacao situacao, Long idAcesso, Long idPedestre,
                            String uniqueIdPedestre) {
    }
}
