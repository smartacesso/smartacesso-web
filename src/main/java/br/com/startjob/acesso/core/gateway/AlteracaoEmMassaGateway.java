package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.AgendamentoLiberacaoPendente;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.RegraAlteracaoEmMassaInput;
import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Port de domínio para operações em massa sobre pedestres e verificação de agendamentos de liberação.
 */
public interface AlteracaoEmMassaGateway {

    /** Pedestre como a tela de alteração em massa do desktop mostra. */
    record PedestreMassa(Long id, String nome, String empresa, boolean sempreLiberado) {
    }

    /**
     * Pedestres (tipo PEDESTRE) não removidos do cliente, por nome, filtrando por parte do nome e pela empresa,
     * até {@code limite}.
     */
    java.util.List<PedestreMassa> pedestresParaMassa(Long idCliente, String nome, Long idEmpresa, int limite);

    /**
     * Filtra a lista de IDs mantendo apenas pedestres ativos do tipo {@code PEDESTRE}
     * pertencentes ao cliente informado.
     */
    List<Long> findIdsPedestresElegiveis(Long idCliente, List<Long> idsCandidatos);

    /**
     * Resolve todos os IDs de pedestres ativos do tipo {@code PEDESTRE} pertencentes ao cliente
     * que correspondem aos filtros informados, excluindo opcionalmente {@code idsExcluidos}.
     */
    List<Long> findIdsPedestresPorFiltro(Long idCliente, PedestreFiltro filtro, List<Long> idsExcluidos);

    /**
     * Executa atualização em lote dos dados organizacionais, {@code sempreLiberado} e/ou substituição
     * de regra de acesso para os pedestres elegíveis, atualizando {@code dataAlteracao} e {@code versao}.
     *
     * @return quantidade de pedestres atualizados
     */
    int aplicarAlteracaoEmMassa(
            Long idCliente,
            List<Long> idsPedestres,
            Long idEmpresa,
            Long idDepartamento,
            Long idCentroCusto,
            Long idCargo,
            Boolean sempreLiberado,
            RegraAlteracaoEmMassaInput regra,
            LocalDateTime agora
    );

    /**
     * Aplica período de agendamento, justificativa, observações e liberação imediata (quando aplicável)
     * em lote para os pedestres elegíveis.
     *
     * @return quantidade de pedestres atualizados
     */
    int aplicarAgendamentoJustificativaEmMassa(
            Long idCliente,
            List<Long> idsPedestres,
            LocalDateTime dataInicio,
            LocalDateTime dataFim,
            String justificativa,
            String observacoes,
            boolean liberarAgora,
            LocalDateTime agora
    );

    /**
     * Busca em lotes (keyset pagination por {@code lastId}) pedestres ativos com agendamento
     * cujo início já chegou ({@code dataInicioPeriodoAgendamento <= agora}) para ativação ou expiração.
     */
    List<AgendamentoLiberacaoPendente> buscarAgendamentosProntosAfterId(
            Long lastId,
            LocalDateTime agora,
            int limite
    );

    /**
     * Ativa a liberação agendada de um pedestre dentro do período vigente.
     */
    int ativarAgendamento(Long idPedestre, String observacoes, LocalDateTime agora);

    /**
     * Expira em lote agendamentos cujo {@code dataFimPeriodoAgendamento < agora},
     * removendo a liberação e restaurando os campos de agendamento.
     */
    int expirarAgendamentosEmLote(List<Long> idsPedestres, String observacoes, LocalDateTime agora);
}
