package br.com.startjob.acesso.core.usecase.alteracaoemmassa;

import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AlteracaoEmMassaGateway;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/**
 * Utilitários internos compartilhados entre os casos de uso de alteração em massa.
 */
final class AlteracaoEmMassaHelper {

    static final int MAX_JUSTIFICATIVA_LENGTH = 30;
    private static final DateTimeFormatter FORMATTER_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private AlteracaoEmMassaHelper() {
    }

    static PedestreFiltro normalizarFiltroPedestre(PedestreFiltro filtro) {
        if (filtro == null) {
            return PedestreFiltro.builder()
                    .tipo(TipoPedestre.PEDESTRE)
                    .build();
        }
        String cpfNormalizado = null;
        if (filtro.getCpf() != null && !filtro.getCpf().isBlank()) {
            String digitos = filtro.getCpf().replaceAll("\\D", "");
            cpfNormalizado = digitos.isEmpty() ? trimToNull(filtro.getCpf()) : digitos;
        }

        return PedestreFiltro.builder()
                .matricula(trimToNull(filtro.getMatricula()))
                .codigoCartaoAcesso(trimToNull(filtro.getCodigoCartaoAcesso()))
                .nome(trimToNull(filtro.getNome()))
                .contato(trimToNull(filtro.getContato()))
                .cpf(cpfNormalizado)
                .rg(trimToNull(filtro.getRg()))
                .tipo(TipoPedestre.PEDESTRE)
                .idEmpresa(filtro.getIdEmpresa())
                .idDepartamento(filtro.getIdDepartamento())
                .idCentroCusto(filtro.getIdCentroCusto())
                .idCargo(filtro.getIdCargo())
                .uuidLocal(trimToNull(filtro.getUuidLocal()))
                .status(filtro.getStatus())
                .possuiFoto(filtro.getPossuiFoto())
                .build();
    }

    static List<Long> resolverIdsPedestresElegiveis(
            AlteracaoEmMassaGateway gateway,
            Long idCliente,
            List<Long> idsPedestres,
            boolean selecionarTodosFiltrados,
            PedestreFiltro filtro,
            List<Long> idsExcluidos
    ) {
        if (selecionarTodosFiltrados) {
            PedestreFiltro filtroNormalizado = normalizarFiltroPedestre(filtro);
            List<Long> excluidosLimpos = idsExcluidos == null
                    ? List.of()
                    : idsExcluidos.stream().filter(Objects::nonNull).distinct().toList();
            List<Long> idsResolvidos = gateway.findIdsPedestresPorFiltro(idCliente, filtroNormalizado, excluidosLimpos);
            if (idsResolvidos == null || idsResolvidos.isEmpty()) {
                throw new BusinessException("Nenhum pedestre encontrado para os filtros informados.");
            }
            return idsResolvidos;
        }

        List<Long> idsCandidatos = idsPedestres == null
                ? List.of()
                : idsPedestres.stream().filter(Objects::nonNull).distinct().toList();

        if (idsCandidatos.isEmpty()) {
            throw new BusinessException("Nenhum pedestre selecionado.");
        }

        List<Long> idsElegiveis = gateway.findIdsPedestresElegiveis(idCliente, idsCandidatos);
        if (idsElegiveis == null || idsElegiveis.isEmpty()) {
            throw new BusinessException("Nenhum pedestre válido encontrado para alteração em massa.");
        }
        return idsElegiveis;
    }

    static boolean mesmoMinutoAgendamento(LocalDateTime d1, LocalDateTime d2) {
        if (d1 == null || d2 == null) {
            return false;
        }
        return d1.truncatedTo(ChronoUnit.MINUTES).equals(d2.truncatedTo(ChronoUnit.MINUTES));
    }

    static String truncarJustificativa(String justificativa) {
        if (justificativa == null) {
            return null;
        }
        return justificativa.length() > MAX_JUSTIFICATIVA_LENGTH
                ? justificativa.substring(0, MAX_JUSTIFICATIVA_LENGTH)
                : justificativa;
    }

    static String montaObservacoesAgendamentoAtivo(LocalDateTime inicio, LocalDateTime fim, String justificativa) {
        String justificativaSalva = justificativa != null ? justificativa : "";
        return "Agendamento liberado | inicio : " + FORMATTER_DATA_HORA.format(inicio)
                + ", fim : " + FORMATTER_DATA_HORA.format(fim)
                + " | JUSTIFICATIVA: " + justificativaSalva;
    }

    static String montaObservacoesAgendamentoExpirado(LocalDateTime agora) {
        return "Atualizado : " + FORMATTER_DATA_HORA.format(agora);
    }

    static String trimToNull(String valor) {
        if (valor == null) {
            return null;
        }
        String trimmed = valor.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
