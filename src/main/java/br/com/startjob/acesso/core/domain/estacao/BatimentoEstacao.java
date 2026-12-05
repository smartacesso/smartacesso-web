package br.com.startjob.acesso.core.domain.estacao;

import java.time.LocalDateTime;

/**
 * Último batimento que a estação mandou para a web (TB_ESTACAO_SAUDE, uma linha por estação).
 *
 * <p>Quem grava é o {@code POST /access/heartbeat}, hoje no legado. O Core manda a cada minuto. Os
 * horários {@code *Epoch} vêm do relógio da estação, em milissegundos.
 *
 * @param catracas "nome:ESTADO;nome:ESTADO", com ESTADO CONNECTED, DISCONNECTED ou ONLY_ENABLED
 */
public record BatimentoEstacao(
        Long idEstacao,
        String nome,
        LocalDateTime batimento,
        Boolean coreOnline,
        Boolean topdataOnline,
        String catracas,
        Long syncPedestreEpoch,
        Long syncLogEpoch,
        Integer syncIntervaloMin,
        Long ultimoEventoFacialEpoch,
        Integer naoGirouUltimaHora,
        String versaoCore,
        Long desvioRelogioSeg,
        Long pendCadastros,
        Long pendAcessos,
        Long pendConsumoCredito,
        Long semUniqueId,
        Boolean tempoRealConectado
) {
}
