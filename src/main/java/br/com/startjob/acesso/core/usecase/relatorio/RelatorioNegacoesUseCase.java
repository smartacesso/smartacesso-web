package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.Contagem;
import br.com.startjob.acesso.core.domain.relatorio.FiltroAcessos;
import br.com.startjob.acesso.core.domain.relatorio.NegacaoBruta;
import br.com.startjob.acesso.core.domain.relatorio.NegacaoPessoa;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioNegacoes;
import br.com.startjob.acesso.core.domain.relatorio.SerieAcessos.Agrupamento;
import br.com.startjob.acesso.core.domain.relatorio.TipoAcesso;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Relatório de negações: para achar a regra, o cadastro ou o equipamento a corrigir.
 * Mesmas permissões e filtros do relatório de acessos; o resultado é sempre "negado".
 */
@Component
@RequiredArgsConstructor
public class RelatorioNegacoesUseCase {

    static final int TOP_MOTIVOS = 10;
    static final int TOP_EQUIPAMENTOS = 10;
    static final int TOP_PESSOAS = 15;
    static final String SEM_MOTIVO = "Sem motivo informado";

    private final AcessoConsultaGateway acessos;
    private final RelatorioAcessosUseCase relatorioAcessos;
    private final NomesDeEquipamento nomesDeEquipamento;

    public RelatorioNegacoes execute(FiltroAcessos filtro) {
        FiltroAcessos validado = relatorioAcessos.validar(filtro);
        // Sem o tipo, para a série trazer liberados e negados e dar a taxa de negação
        FiltroAcessos todos = comTipo(validado, null);
        FiltroAcessos negados = comTipo(validado, TipoAcesso.INATIVO);

        boolean porHora = Duration.between(todos.inicio(), todos.fim()).compareTo(Duration.ofDays(1)) <= 0;
        List<Contagem> pontos = porHora
                ? RelatorioAcessosUseCase.preencherHoras(acessos.contarPorHora(todos))
                : RelatorioAcessosUseCase.preencherDias(acessos.contarPorDia(todos),
                        todos.inicio().toLocalDate(), todos.fim());
        long totalNegados = pontos.stream().mapToLong(Contagem::negados).sum();
        long tentativas = pontos.stream().mapToLong(Contagem::total).sum();

        Duration duracao = Duration.between(negados.inicio(), negados.fim());
        FiltroAcessos anterior = new FiltroAcessos(negados.idCliente(), negados.inicio().minus(duracao),
                negados.inicio(), TipoAcesso.INATIVO, negados.sentido(), negados.equipamento(), negados.origem(),
                negados.idEmpresa(), negados.nome());

        return new RelatorioNegacoes(
                porHora ? Agrupamento.HORA : Agrupamento.DIA,
                totalNegados,
                tentativas,
                acessos.contarPessoas(negados),
                acessos.contar(anterior),
                pontos,
                maiores(ConsultarPainelUseCase.agruparPorChave(acessos.contarPorRazao(negados), SEM_MOTIVO),
                        TOP_MOTIVOS),
                maiores(NomesDeEquipamento.renomearContagens(nomesDeEquipamento.doCliente(negados.idCliente()),
                        ConsultarPainelUseCase.agruparPorChave(acessos.contarPorEquipamento(negados),
                                "Sem equipamento")), TOP_EQUIPAMENTOS),
                porPessoa(acessos.contarPorPessoaERazao(negados)));
    }

    /** Soma os motivos de cada pessoa (ou cartão) e guarda o mais frequente. */
    static List<NegacaoPessoa> porPessoa(List<NegacaoBruta> linhas) {
        record Chave(Long idPedestre, String cartao) {
        }
        Map<Chave, List<NegacaoBruta>> grupos = new LinkedHashMap<>();
        for (NegacaoBruta l : linhas) {
            Chave chave = new Chave(l.idPedestre(), l.idPedestre() == null ? Objects.toString(l.cartao(), "") : null);
            grupos.computeIfAbsent(chave, k -> new ArrayList<>()).add(l);
        }
        return grupos.values().stream()
                .map(g -> {
                    NegacaoBruta primeira = g.getFirst();
                    long total = g.stream().mapToLong(NegacaoBruta::quantidade).sum();
                    NegacaoBruta principal = g.stream()
                            .max(Comparator.comparingLong(NegacaoBruta::quantidade)).orElse(primeira);
                    String motivo = principal.razao() == null || principal.razao().isBlank()
                            ? SEM_MOTIVO : principal.razao().trim();
                    return new NegacaoPessoa(primeira.idPedestre(), primeira.nome(), primeira.tipo(),
                            primeira.matricula(), primeira.empresa(),
                            primeira.idPedestre() == null ? primeira.cartao() : null, total, motivo);
                })
                .sorted(Comparator.comparingLong(NegacaoPessoa::total).reversed()
                        .thenComparing(p -> Objects.toString(p.nome(), "")))
                .limit(TOP_PESSOAS)
                .toList();
    }

    private static List<Contagem> maiores(List<Contagem> contagens, int limite) {
        return contagens.stream()
                .filter(c -> c.negados() > 0)
                .sorted(Comparator.comparingLong(Contagem::negados).reversed())
                .limit(limite).toList();
    }

    private static FiltroAcessos comTipo(FiltroAcessos f, TipoAcesso tipo) {
        return new FiltroAcessos(f.idCliente(), f.inicio(), f.fim(), tipo, f.sentido(), f.equipamento(),
                f.origem(), f.idEmpresa(), f.nome());
    }
}
