package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.estacao.ResumoSaude;
import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao;

import java.time.LocalDateTime;
import java.util.List;

public record SaudeEstacoesResponse(
        LocalDateTime agora,
        long semSinalAposSegundos,
        List<EstacaoResponse> estacoes,
        long criticas,
        long semSinal,
        long atencao,
        long ok,
        long catracas,
        long catracasDesconectadas,
        /** Aviso do servidor (ex.: MySQL com pouca memória); nulo quando está tudo certo. */
        String avisoServidor
) {

    /**
     * @param situacao CRITICA, SEM_SINAL, ATENCAO ou OK
     * @param desvioRelogioSeg relógio da estação menos o do servidor; positivo: estação adiantada
     * @param catracas estado do último batimento: CONECTADA, DESCONECTADA, MONITORADA ou DESCONHECIDO
     */
    public record EstacaoResponse(
            Long idEstacao,
            String nome,
            String situacao,
            List<String> motivos,
            List<String> avisos,
            LocalDateTime batimento,
            long segundosSemBatimento,
            Boolean coreOnline,
            Boolean topdataOnline,
            Boolean tempoRealConectado,
            String versaoCore,
            Long desvioRelogioSeg,
            List<CatracaResponse> catracas,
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
        static EstacaoResponse from(SaudeEstacao e) {
            return new EstacaoResponse(e.idEstacao(), e.nome(), e.situacao().name(), e.motivos(), e.avisos(),
                    e.batimento(), e.segundosSemBatimento(), e.coreOnline(), e.topdataOnline(),
                    e.tempoRealConectado(), e.versaoCore(), e.desvioRelogioSeg(),
                    e.catracas().stream().map(c -> new CatracaResponse(c.nome(), c.estado().name())).toList(),
                    e.ultimoSyncCadastros(), e.ultimoEnvioAcessos(), e.syncIntervaloMin(), e.ultimoEventoFacial(),
                    e.naoGirouUltimaHora(), e.pendCadastros(), e.pendAcessos(), e.pendConsumoCredito(),
                    e.semUniqueId());
        }
    }

    public record CatracaResponse(String nome, String estado) {
    }

    public static SaudeEstacoesResponse from(ResumoSaude r, long semSinalAposSegundos, String avisoServidor) {
        return new SaudeEstacoesResponse(r.agora(), semSinalAposSegundos,
                r.estacoes().stream().map(EstacaoResponse::from).toList(),
                r.criticas(), r.semSinal(), r.atencao(), r.ok(), r.catracas(), r.catracasDesconectadas(),
                avisoServidor);
    }
}
