package br.com.startjob.acesso.core.domain.estacao;

import java.time.LocalDateTime;
import java.util.List;

/** Estação avaliada por {@link AvaliacaoSaude}. Os dados são os do último batimento. */
public record SaudeEstacao(
        Long idEstacao,
        String nome,
        Situacao situacao,
        /* Por que está crítica. Mesmas regras do legado. */
        List<String> motivos,
        /* O que merece olhar, mas não para a portaria. */
        List<String> avisos,
        LocalDateTime batimento,
        long segundosSemBatimento,
        Boolean coreOnline,
        Boolean topdataOnline,
        Boolean tempoRealConectado,
        String versaoCore,
        Long desvioRelogioSeg,
        List<Catraca> catracas,
        LocalDateTime ultimoSyncCadastros,
        LocalDateTime ultimoEnvioAcessos,
        Integer syncIntervaloMin,
        LocalDateTime ultimoEventoFacial,
        Integer naoGirouUltimaHora,
        Long pendCadastros,
        Long pendAcessos,
        Long pendConsumoCredito,
        Long semUniqueId
) {

    /** Na ordem em que aparecem na tela: o que precisa de alguém primeiro. */
    public enum Situacao { CRITICA, SEM_SINAL, ATENCAO, OK }

    public enum EstadoCatraca { CONECTADA, DESCONECTADA, MONITORADA, DESCONHECIDO }

    public record Catraca(String nome, EstadoCatraca estado) {
    }
}
