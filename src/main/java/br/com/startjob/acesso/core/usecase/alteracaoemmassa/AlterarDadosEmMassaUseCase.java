package br.com.startjob.acesso.core.usecase.alteracaoemmassa;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.AlterarDadosEmMassaInput;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.RegraAlteracaoEmMassaInput;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.ResultadoAlteracaoEmMassa;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AlteracaoEmMassaGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.EmpresaGateway;
import br.com.startjob.acesso.core.gateway.RegraGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * Executa alteração em massa de dados organizacionais (empresa/departamento/centro de custo/cargo),
 * sinalização {@code sempreLiberado} e/ou substituição de regra de acesso para pedestres selecionados.
 * <p>
 * Espelha e otimiza {@code AlteracoesEmMassaController.iniciarAlteracaoEmMassa()} +
 * {@code PedestreEJB.alterarEmMassa()} do legado.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class AlterarDadosEmMassaUseCase {

    private final AlteracaoEmMassaGateway alteracaoEmMassaGateway;
    private final EmpresaGateway empresaGateway;
    private final RegraGateway regraGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final DesktopSyncGateway desktopSyncGateway;

    @Transactional
    public ResultadoAlteracaoEmMassa execute(AlterarDadosEmMassaInput input) {
        if (input == null) {
            throw new BusinessException("Dados da alteração em massa não informados.");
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

        if (input.getSempreLiberado() != null
                && !permissoes.contains(WebPermissao.PEDESTRE_EXCLUIR.getCodigo())) {
            throw new BusinessException("Você não possui permissão para alterar 'Sempre liberado' em massa.");
        }

        return aplicarNoCliente(idCliente, input);
    }

    /**
     * Mesmas validações e gravação, sem a permissão web: para o desktop da portaria, com o cliente do JWT de
     * estação (alteracao-massa do legado). Quem libera o menu no desktop é o Core.
     */
    @Transactional
    public ResultadoAlteracaoEmMassa aplicarNoCliente(Long idCliente, AlterarDadosEmMassaInput input) {
        if (input == null) {
            throw new BusinessException("Dados da alteração em massa não informados.");
        }

        boolean temEmpresa = input.getIdEmpresa() != null;
        boolean temSubOrganizacaoSemEmpresa = !temEmpresa && (
                input.getIdDepartamento() != null
                        || input.getIdCentroCusto() != null
                        || input.getIdCargo() != null
        );
        if (temSubOrganizacaoSemEmpresa) {
            throw new BusinessException("Informe a empresa para alterar departamento, centro de custo ou cargo.");
        }

        boolean temSempreLiberado = input.getSempreLiberado() != null;
        boolean temRegra = input.getRegra() != null && input.getRegra().getIdRegra() != null;

        if (!temEmpresa && !temSempreLiberado && !temRegra) {
            throw new BusinessException("Informe ao menos um campo para alteração em massa.");
        }

        if (temEmpresa) {
            validarOrganizacao(
                    idCliente,
                    input.getIdEmpresa(),
                    input.getIdDepartamento(),
                    input.getIdCentroCusto(),
                    input.getIdCargo()
            );
        }

        RegraAlteracaoEmMassaInput regraNormalizada = temRegra
                ? validarENormalizarRegra(idCliente, input.getRegra())
                : null;

        List<Long> idsElegiveis = AlteracaoEmMassaHelper.resolverIdsPedestresElegiveis(
                alteracaoEmMassaGateway,
                idCliente,
                input.getIdsPedestres(),
                input.isSelecionarTodosFiltrados(),
                input.getFiltro(),
                input.getIdsExcluidos()
        );

        int totalAtualizados = alteracaoEmMassaGateway.aplicarAlteracaoEmMassa(
                idCliente,
                idsElegiveis,
                input.getIdEmpresa(),
                input.getIdDepartamento(),
                input.getIdCentroCusto(),
                input.getIdCargo(),
                input.getSempreLiberado(),
                regraNormalizada,
                LocalDateTime.now()
        );

        desktopSyncGateway.notificarSyncImediato(idCliente);

        log.info("Alteração em massa executada com sucesso. idCliente={} totalAtualizados={} empresa={} sempreLiberado={} regra={}",
                idCliente, totalAtualizados, input.getIdEmpresa(), input.getSempreLiberado(),
                regraNormalizada != null ? regraNormalizada.getIdRegra() : null);

        return ResultadoAlteracaoEmMassa.builder()
                .totalAtualizados(totalAtualizados)
                .organizacaoAtualizada(temEmpresa)
                .sempreLiberadoAtualizado(temSempreLiberado)
                .regraAtualizada(temRegra)
                .mensagem("Alteração em massa executada com sucesso.")
                .build();
    }

    private void validarOrganizacao(
            Long idCliente,
            Long idEmpresa,
            Long idDepartamento,
            Long idCentroCusto,
            Long idCargo
    ) {
        Empresa empresa = empresaGateway.findById(idEmpresa)
                .orElseThrow(() -> new BusinessException("Empresa não encontrada."));

        if (Boolean.TRUE.equals(empresa.getRemovido())) {
            throw new BusinessException("Empresa não encontrada.");
        }

        if (empresa.getCliente() == null || !idCliente.equals(empresa.getCliente().getId())) {
            throw new BusinessException("A empresa selecionada não pertence ao seu cliente.");
        }

        if (idDepartamento != null) {
            boolean existeDepto = empresa.getDepartamentos() != null
                    && empresa.getDepartamentos().stream()
                    .anyMatch(d -> idDepartamento.equals(d.getId()) && !Boolean.TRUE.equals(d.getRemovido()));
            if (!existeDepto) {
                throw new BusinessException("Departamento não encontrado na empresa selecionada.");
            }
        }

        if (idCentroCusto != null) {
            boolean existeCentro = empresa.getCentros() != null
                    && empresa.getCentros().stream()
                    .anyMatch(c -> idCentroCusto.equals(c.getId()) && !Boolean.TRUE.equals(c.getRemovido()));
            if (!existeCentro) {
                throw new BusinessException("Centro de custo não encontrado na empresa selecionada.");
            }
        }

        if (idCargo != null) {
            boolean existeCargo = empresa.getCargos() != null
                    && empresa.getCargos().stream()
                    .anyMatch(ca -> idCargo.equals(ca.getId()) && !Boolean.TRUE.equals(ca.getRemovido()));
            if (!existeCargo) {
                throw new BusinessException("Cargo não encontrado na empresa selecionada.");
            }
        }
    }

    private RegraAlteracaoEmMassaInput validarENormalizarRegra(Long idCliente, RegraAlteracaoEmMassaInput entrada) {
        Regra regra = regraGateway.findById(entrada.getIdRegra())
                .orElseThrow(() -> new BusinessException("Regra de acesso não encontrada."));

        if (Boolean.TRUE.equals(regra.getRemovido())) {
            throw new BusinessException("Regra de acesso não encontrada.");
        }

        if (regra.getCliente() == null || !idCliente.equals(regra.getCliente().getId())) {
            throw new BusinessException("A regra de acesso não pertence ao seu cliente.");
        }

        if (regra.getStatus() != null && !Status.ATIVO.equals(regra.getStatus())) {
            throw new BusinessException("A regra de acesso selecionada está inativa.");
        }

        if (TipoPedestre.VISITANTE.equals(regra.getTipoPedestre())) {
            throw new BusinessException("A regra selecionada é exclusiva para visitantes.");
        }

        TipoRegra tipo = regra.getTipo();
        Long qtdeCreditos = entrada.getQtdeDeCreditos();
        Long qtdeTotalCreditos = null;
        Long diasValidadeCredito = entrada.getDiasValidadeCredito();
        LocalDate dataInicioPeriodo = entrada.getDataInicioPeriodo();
        LocalDate dataFimPeriodo = entrada.getDataFimPeriodo();
        LocalDate dataInicioEscala33 = entrada.getDataInicioEscala3_3();

        if (TipoRegra.ACESSO_CREDITO.equals(tipo)) {
            if (qtdeCreditos == null) {
                qtdeCreditos = regra.getQtdeDeCreditos();
            }
            if (qtdeCreditos != null && qtdeCreditos < 0) {
                throw new BusinessException("A quantidade de créditos não pode ser negativa.");
            }
            if (diasValidadeCredito == null) {
                diasValidadeCredito = regra.getDiasValidadeCredito();
            }
            if (diasValidadeCredito != null && diasValidadeCredito < 0) {
                throw new BusinessException("Os dias de validade de crédito não podem ser negativos.");
            }
            qtdeTotalCreditos = qtdeCreditos;
        } else if (TipoRegra.ACESSO_PERIODO.equals(tipo)) {
            if (dataInicioPeriodo == null) {
                dataInicioPeriodo = regra.getDataInicioPeriodo();
            }
            if (dataFimPeriodo == null) {
                dataFimPeriodo = regra.getDataFimPeriodo();
            }
            if (dataInicioPeriodo == null || dataFimPeriodo == null) {
                throw new BusinessException("As datas inicial e final do período são obrigatórias.");
            }
            if (dataInicioPeriodo.isAfter(dataFimPeriodo)) {
                throw new BusinessException("A data inicial do período não pode ser posterior à data final.");
            }
        } else if (TipoRegra.ACESSO_UNICO.equals(tipo)) {
            qtdeCreditos = 1L;
            qtdeTotalCreditos = 1L;
        } else if (TipoRegra.ACESSO_ESCALA_3_3.equals(tipo)) {
            if (dataInicioPeriodo == null) {
                dataInicioPeriodo = regra.getDataInicioPeriodo();
            }
            if (dataInicioEscala33 == null) {
                dataInicioEscala33 = dataInicioPeriodo;
            }
        }

        return RegraAlteracaoEmMassaInput.builder()
                .idRegra(regra.getId())
                .validade(entrada.getValidade())
                .qtdeDeCreditos(qtdeCreditos)
                .qtdeTotalDeCreditos(qtdeTotalCreditos)
                .diasValidadeCredito(diasValidadeCredito)
                .dataInicioPeriodo(dataInicioPeriodo)
                .dataFimPeriodo(dataFimPeriodo)
                .dataInicioEscala3_3(dataInicioEscala33)
                .build();
    }
}
