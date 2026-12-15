package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.estacao.BatimentoEstacao;
import br.com.startjob.acesso.core.domain.relatorio.Contagem;
import br.com.startjob.acesso.core.domain.relatorio.FiltroAcessos;
import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.domain.relatorio.PedidoExcecao;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioLiberacoes;
import br.com.startjob.acesso.core.domain.relatorio.SerieAcessos.Agrupamento;
import br.com.startjob.acesso.core.domain.relatorio.TipoAcesso;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import br.com.startjob.acesso.core.gateway.EstacaoSaudeGateway;
import br.com.startjob.acesso.core.gateway.SolicitacaoLiberacaoGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Liberações fora da regra: as manuais do operador e os pedidos de exceção. Permissão própria do
 * legado (WEB_RELATORIO_LIBERACOES_VER), independente das de acessos.
 */
@Component
@RequiredArgsConstructor
public class RelatorioLiberacoesUseCase {

    static final int TOP = 10;
    static final int LIMITE_PEDIDOS = 200;
    /** Pedidos lidos para os totais. Acima disso os totais são do período mais recente. */
    static final int MAX_PEDIDOS_CALCULO = 5_000;

    private final AcessoConsultaGateway acessos;
    private final SolicitacaoLiberacaoGateway solicitacoes;
    private final EstacaoSaudeGateway estacoes;
    private final ContextoRelatorio contextoRelatorio;
    private final NomesDeEquipamento nomesDeEquipamento;

    public RelatorioLiberacoes execute(LocalDateTime inicio, LocalDateTime fim, String equipamento) {
        FiltroAcessos manuais = filtro(inicio, fim, equipamento);
        FiltroAcessos liberados = new FiltroAcessos(manuais.idCliente(), inicio, fim, TipoAcesso.ATIVO, null,
                equipamento, null, null, null);

        boolean porHora = Duration.between(inicio, fim).compareTo(Duration.ofDays(1)) <= 0;
        List<Contagem> pontos = porHora
                ? RelatorioAcessosUseCase.preencherHoras(acessos.contarPorHora(manuais))
                : RelatorioAcessosUseCase.preencherDias(acessos.contarPorDia(manuais), inicio.toLocalDate(), fim);
        long totalManuais = pontos.stream().mapToLong(Contagem::total).sum();

        Duration duracao = Duration.between(inicio, fim);
        FiltroAcessos anterior = new FiltroAcessos(manuais.idCliente(), inicio.minus(duracao), inicio, null, null,
                equipamento, OrigemAcesso.LIBERACAO_MANUAL, null, null);

        List<PedidoExcecao> pedidos = solicitacoes.listar(manuais.idCliente(), inicio, fim, equipamento,
                MAX_PEDIDOS_CALCULO);
        long aprovados = contar(pedidos, "APROVADA");
        long recusados = contar(pedidos, "RECUSADA");
        long pendentes = contar(pedidos, "PENDENTE");
        Long mediaDecisao = mediaMinutos(pedidos);

        Map<Long, String> nomes = new HashMap<>();
        for (BatimentoEstacao b : estacoes.listar(manuais.idCliente())) {
            if (b.nome() != null && !b.nome().isBlank()) {
                nomes.put(b.idEstacao(), b.nome().trim());
            }
        }

        return new RelatorioLiberacoes(
                porHora ? Agrupamento.HORA : Agrupamento.DIA,
                totalManuais,
                acessos.contar(anterior),
                acessos.contar(liberados),
                pontos,
                maiores(ConsultarPainelUseCase.agruparPorChave(acessos.contarPorRazao(manuais), "Sem motivo informado")),
                maiores(NomesDeEquipamento.renomearContagens(nomesDeEquipamento.doCliente(manuais.idCliente()),
                        ConsultarPainelUseCase.agruparPorChave(acessos.contarPorEquipamento(manuais),
                                "Sem equipamento"))),
                pedidos.size(), aprovados, recusados, pendentes, mediaDecisao,
                pedidos.stream().limit(LIMITE_PEDIDOS).toList(),
                LIMITE_PEDIDOS,
                nomes);
    }

    /** As liberações manuais do período, da mais recente para a mais antiga. */
    public Page<LinhaAcesso> lista(LocalDateTime inicio, LocalDateTime fim, String equipamento, Pageable pageable) {
        Pageable p = PageRequest.of(pageable.getPageNumber(),
                Math.min(pageable.getPageSize(), RelatorioAcessosUseCase.MAX_PAGINA));
        return acessos.buscar(filtro(inicio, fim, equipamento), p);
    }

    private FiltroAcessos filtro(LocalDateTime inicio, LocalDateTime fim, String equipamento) {
        Long cliente = contextoRelatorio.exigir(WebPermissao.RELATORIO_LIBERACOES_VER).idCliente();
        RelatorioAcessosUseCase.validarPeriodo(inicio, fim);
        return new FiltroAcessos(cliente, inicio, fim, null, null, equipamento, OrigemAcesso.LIBERACAO_MANUAL,
                null, null);
    }

    private static long contar(List<PedidoExcecao> pedidos, String status) {
        return pedidos.stream().filter(p -> status.equals(p.status())).count();
    }

    static Long mediaMinutos(List<PedidoExcecao> pedidos) {
        List<Long> minutos = pedidos.stream()
                .filter(p -> p.dataDecisao() != null && p.dataPedido() != null)
                .map(p -> Math.max(0, Duration.between(p.dataPedido(), p.dataDecisao()).toMinutes()))
                .toList();
        if (minutos.isEmpty()) {
            return null;
        }
        return Math.round(minutos.stream().mapToLong(Long::longValue).average().orElse(0));
    }

    private static List<Contagem> maiores(List<Contagem> contagens) {
        return contagens.stream()
                .sorted(Comparator.comparingLong(Contagem::total).reversed())
                .limit(TOP).toList();
    }
}
