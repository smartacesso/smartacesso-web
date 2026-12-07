package br.com.startjob.acesso.core.usecase.alteracaoemmassa;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.ResultadoJustificativaEmMassa;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.SalvarJustificativaEmMassaInput;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AlteracaoEmMassaGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * Define período e justificativa (agendamento de liberação) em massa para pedestres selecionados.
 * <p>
 * Espelha {@code AlteracoesEmMassaController.salvarJustificativa()} +
 * {@code PedestreEJB.salvarJustificativa()} / {@code adicionarAgendamento()} do legado,
 * otimizado para execução em lote sem carregar entidades completas (fotos/coleções).
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class SalvarJustificativaEmMassaUseCase {

    private final AlteracaoEmMassaGateway alteracaoEmMassaGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final DesktopSyncGateway desktopSyncGateway;

    @Transactional
    public ResultadoJustificativaEmMassa execute(SalvarJustificativaEmMassaInput input) {
        return execute(input, LocalDateTime.now());
    }

    @Transactional
    public ResultadoJustificativaEmMassa execute(SalvarJustificativaEmMassaInput input, LocalDateTime agora) {
        if (input == null) {
            throw new BusinessException("Dados da justificativa não informados.");
        }

        Usuario usuarioLogado = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));

        if (usuarioLogado.getCliente() == null || usuarioLogado.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        Long idCliente = usuarioLogado.getCliente().getId();

        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado);
        if (!permissoes.contains(WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo())) {
            throw new BusinessException("Você não possui permissão para executar alterações em massa.");
        }

        return salvarNoCliente(idCliente, input, agora);
    }

    /** Sem a permissão web: para o desktop da portaria, com o cliente do JWT de estação. */
    @Transactional
    public ResultadoJustificativaEmMassa salvarNoCliente(Long idCliente, SalvarJustificativaEmMassaInput input,
                                                         LocalDateTime agora) {
        if (input == null) {
            throw new BusinessException("Dados da justificativa não informados.");
        }

        LocalDateTime dataInicio = input.getDataInicio();
        LocalDateTime dataFim = input.getDataFim();

        if (dataInicio == null || dataFim == null) {
            throw new BusinessException("Informe data de início e fim.");
        }
        if (dataInicio.isAfter(dataFim)) {
            throw new BusinessException("A data de início deve ser antes da data de fim.");
        }

        List<Long> idsElegiveis = AlteracaoEmMassaHelper.resolverIdsPedestresElegiveis(
                alteracaoEmMassaGateway,
                idCliente,
                input.getIdsPedestres(),
                input.isSelecionarTodosFiltrados(),
                input.getFiltro(),
                input.getIdsExcluidos()
        );

        LocalDateTime referenciaAgora = agora != null ? agora : LocalDateTime.now();
        boolean inicioIgualFim = AlteracaoEmMassaHelper.mesmoMinutoAgendamento(dataInicio, dataFim);
        boolean dentroDoPeriodo = !referenciaAgora.isBefore(dataInicio) && !referenciaAgora.isAfter(dataFim);
        boolean liberarAgora = inicioIgualFim || dentroDoPeriodo;

        String justificativaSalva = AlteracaoEmMassaHelper.truncarJustificativa(input.getJustificativa());
        String observacoes = AlteracaoEmMassaHelper.montaObservacoesAgendamentoAtivo(
                dataInicio, dataFim, justificativaSalva);

        int totalAtualizados = alteracaoEmMassaGateway.aplicarAgendamentoJustificativaEmMassa(
                idCliente,
                idsElegiveis,
                dataInicio,
                dataFim,
                justificativaSalva,
                observacoes,
                liberarAgora,
                referenciaAgora
        );

        desktopSyncGateway.notificarSyncImediato(idCliente);

        log.info("Justificativa/agendamento em massa salvo com sucesso. idCliente={} totalAtualizados={} liberarAgora={} inicio={} fim={}",
                idCliente, totalAtualizados, liberarAgora, dataInicio, dataFim);

        return ResultadoJustificativaEmMassa.builder()
                .totalAtualizados(totalAtualizados)
                .liberadoImediatamente(liberarAgora)
                .mensagem("Alteração em massa executada com sucesso.")
                .build();
    }
}
