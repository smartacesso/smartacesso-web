package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.relatorio.EventoPresenca;
import br.com.startjob.acesso.core.domain.relatorio.FaixasRefeicao;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioRefeicoes;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import br.com.startjob.acesso.core.gateway.EmpresaGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Contagem de refeições por empresa, como o relatório de refeição do legado: entradas liberadas das
 * pessoas da empresa, classificadas pelas faixas de horário da empresa (FaixasRefeicao).
 */
@Component
@RequiredArgsConstructor
public class RelatorioRefeicoesUseCase {

    static final int MAX_DIAS = 62;

    private final AcessoConsultaGateway acessos;
    private final EmpresaGateway empresas;
    private final ContextoRelatorio contextoRelatorio;

    public RelatorioRefeicoes execute(LocalDate de, LocalDate ate, Long idEmpresa) {
        Long cliente = contextoRelatorio.exigir(WebPermissao.RELATORIO_REFEICAO_VER).idCliente();
        if (de == null || ate == null || ate.isBefore(de)) {
            throw new BusinessException("Informe um período válido.");
        }
        if (ChronoUnit.DAYS.between(de, ate) + 1 > MAX_DIAS) {
            throw new BusinessException("O período pode ter no máximo " + MAX_DIAS + " dias.");
        }
        if (idEmpresa == null) {
            throw new BusinessException("Escolha a empresa: as faixas de refeição são de cada empresa.");
        }
        Empresa empresa = empresas.findById(idEmpresa)
                .filter(e -> !Boolean.TRUE.equals(e.getRemovido()))
                .filter(e -> e.getCliente() != null && cliente.equals(e.getCliente().getId()))
                .orElseThrow(() -> new BusinessException("Empresa não encontrada."));

        var tabela = FaixasRefeicao.daEmpresa(empresa.getNome()).orElse(null);
        if (tabela == null) {
            return new RelatorioRefeicoes(empresa.getNome(), null, List.of(), 0, 0, List.of());
        }
        Map<String, Long> contagem = new LinkedHashMap<>();
        tabela.refeicoes().forEach(r -> contagem.put(r, 0L));
        Map<LocalDate, Long> porDia = new LinkedHashMap<>();
        for (LocalDate d = de; !d.isAfter(ate); d = d.plusDays(1)) {
            porDia.put(d, 0L);
        }
        long fora = 0;
        for (EventoPresenca p : acessos.passagensLiberadas(cliente, de.atStartOfDay(), ate.plusDays(1).atStartOfDay(),
                null, idEmpresa)) {
            if (!p.entrada()) {
                continue;
            }
            String refeicao = tabela.classificar(p.data());
            if (FaixasRefeicao.FORA.equals(refeicao)) {
                fora++;
                continue;
            }
            contagem.merge(refeicao, 1L, Long::sum);
            porDia.merge(p.data().toLocalDate(), 1L, Long::sum);
        }
        List<RelatorioRefeicoes.Item> itens = new ArrayList<>();
        contagem.forEach((r, q) -> itens.add(new RelatorioRefeicoes.Item(r, q)));
        List<RelatorioRefeicoes.Dia> dias = new ArrayList<>();
        porDia.forEach((d, q) -> dias.add(new RelatorioRefeicoes.Dia(d, q)));
        return new RelatorioRefeicoes(empresa.getNome(), tabela.nome(), itens,
                itens.stream().mapToLong(RelatorioRefeicoes.Item::quantidade).sum(), fora, dias);
    }
}
