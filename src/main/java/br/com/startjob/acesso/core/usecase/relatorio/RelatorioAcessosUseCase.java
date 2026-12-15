package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.Contagem;
import br.com.startjob.acesso.core.domain.relatorio.ContagemBruta;
import br.com.startjob.acesso.core.domain.relatorio.FiltroAcessos;
import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.domain.relatorio.SerieAcessos;
import br.com.startjob.acesso.core.domain.relatorio.SerieAcessos.Agrupamento;
import br.com.startjob.acesso.core.domain.relatorio.TipoAcesso;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Relatório de acessos: tabela paginada, totais para gráfico e exportação.
 *
 * <p>Quem só tem permissão de relatório de visitantes vê apenas visitantes.
 */
@Component
@RequiredArgsConstructor
public class RelatorioAcessosUseCase {

    static final long MAX_DIAS = 366;
    static final int MAX_PAGINA = 200;
    public static final long LIMITE_EXPORTACAO = 100_000;
    private static final int LOTE_EXPORTACAO = 2_000;
    private static final int TOP_EQUIPAMENTOS = 10;

    private final AcessoConsultaGateway acessos;
    private final ContextoRelatorio contextoRelatorio;
    private final Clock clock;

    public Page<LinhaAcesso> buscar(FiltroAcessos filtro, Pageable pageable) {
        FiltroAcessos f = validar(filtro);
        Pageable p = pageable.getPageSize() > MAX_PAGINA
                ? PageRequest.of(pageable.getPageNumber(), MAX_PAGINA)
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return acessos.buscar(f, p);
    }

    public SerieAcessos serie(FiltroAcessos filtro) {
        FiltroAcessos f = validar(filtro);
        boolean porHora = Duration.between(f.inicio(), f.fim()).compareTo(Duration.ofDays(1)) <= 0;

        List<Contagem> pontos = porHora
                ? preencherHoras(acessos.contarPorHora(f))
                : preencherDias(acessos.contarPorDia(f), f.inicio().toLocalDate(), f.fim());

        long liberados = 0, negados = 0, naoGirou = 0;
        for (Contagem c : pontos) {
            liberados += c.liberados();
            negados += c.negados();
            naoGirou += c.naoGirou();
        }

        List<Contagem> porEquipamento = ConsultarPainelUseCase
                .agruparPorChave(acessos.contarPorEquipamento(f), "Sem equipamento").stream()
                .sorted(Comparator.comparingLong(Contagem::total).reversed())
                .limit(TOP_EQUIPAMENTOS).toList();

        Duration duracao = Duration.between(f.inicio(), f.fim());
        FiltroAcessos anterior = new FiltroAcessos(f.idCliente(), f.inicio().minus(duracao), f.inicio(),
                f.tipo(), f.sentido(), f.equipamento(), f.origem(), f.idEmpresa(), f.nome());

        return new SerieAcessos(
                porHora ? Agrupamento.HORA : Agrupamento.DIA,
                liberados + negados + naoGirou, liberados, negados, naoGirou,
                acessos.contarPessoas(f),
                pontos,
                porEquipamento,
                acessos.contar(anterior));
    }

    /**
     * Entrega todas as linhas do filtro, em lotes, para quem escreve o arquivo.
     *
     * @return quantidade de linhas entregues
     */
    public long exportar(FiltroAcessos filtro, Consumer<LinhaAcesso> destino) {
        FiltroAcessos f = validar(filtro);
        long total = acessos.contar(f);
        if (total > LIMITE_EXPORTACAO) {
            throw new BusinessException(String.format(
                    "O filtro tem %d acessos. O limite para exportar é %d. Diminua o período ou use mais filtros.",
                    total, LIMITE_EXPORTACAO));
        }
        // Antes: páginas com OFFSET (cada lote relia tudo o que já tinha saído) e uma contagem do
        // período inteiro por lote. Agora cada lote continua da última linha entregue.
        long entregues = 0;
        LinhaAcesso ultima = null;
        while (entregues < total) {
            List<LinhaAcesso> lote = acessos.proximoLote(f, ultima, LOTE_EXPORTACAO);
            if (lote.isEmpty()) {
                break;
            }
            lote.forEach(destino);
            entregues += lote.size();
            ultima = lote.getLast();
            if (lote.size() < LOTE_EXPORTACAO) {
                break;
            }
        }
        return entregues;
    }

    /** Equipamentos que aparecem nos acessos dos últimos 90 dias, para o filtro. */
    public List<String> equipamentos() {
        Long cliente = contexto().idCliente();
        return acessos.equipamentos(cliente, LocalDate.now(clock).minusDays(90).atStartOfDay());
    }

    private ContextoRelatorio.Contexto contexto() {
        return contextoRelatorio.exigir(WebPermissao.RELATORIO_PEDESTRE_VER, WebPermissao.RELATORIO_VISITANTE_VER);
    }

    /** Período válido, cliente do usuário e, para quem só vê visitantes, só visitantes. */
    FiltroAcessos validar(FiltroAcessos filtro) {
        ContextoRelatorio.Contexto ctx = contexto();
        validarPeriodo(filtro.inicio(), filtro.fim());
        FiltroAcessos f = filtro.comCliente(ctx.idCliente());
        if (!ctx.tem(WebPermissao.RELATORIO_PEDESTRE_VER)) {
            f = new FiltroAcessos(f.idCliente(), f.inicio(), f.fim(), f.tipo(), f.sentido(), f.equipamento(),
                    OrigemAcesso.VISITANTE, f.idEmpresa(), f.nome());
        }
        return f;
    }

    /** Período [inicio, fim) obrigatório e de até {@link #MAX_DIAS} dias. */
    static void validarPeriodo(LocalDateTime inicio, LocalDateTime fim) {
        if (inicio == null || fim == null) {
            throw new BusinessException("Informe o período.");
        }
        if (!fim.isAfter(inicio)) {
            throw new BusinessException("O fim do período deve ser depois do início.");
        }
        if (Duration.between(inicio, fim).toDays() > MAX_DIAS) {
            throw new BusinessException("O período pode ter no máximo " + MAX_DIAS + " dias.");
        }
    }

    static List<Contagem> preencherHoras(List<ContagemBruta> brutas) {
        Map<String, Contagem> mapa = new LinkedHashMap<>();
        for (int h = 0; h < 24; h++) {
            mapa.put(String.valueOf(h), Contagem.vazia(String.valueOf(h)));
        }
        for (ContagemBruta c : brutas) {
            mapa.computeIfPresent(c.chave(), (k, v) -> v.somar(TipoAcesso.de(c.tipo()), c.quantidade()));
        }
        return new ArrayList<>(mapa.values());
    }

    static List<Contagem> preencherDias(List<ContagemBruta> brutas, LocalDate de, LocalDateTime ate) {
        Map<String, Contagem> mapa = new LinkedHashMap<>();
        for (LocalDate d = de; d.atStartOfDay().isBefore(ate); d = d.plusDays(1)) {
            mapa.put(d.toString(), Contagem.vazia(d.toString()));
        }
        for (ContagemBruta c : brutas) {
            mapa.computeIfPresent(c.chave(), (k, v) -> v.somar(TipoAcesso.de(c.tipo()), c.quantidade()));
        }
        return new ArrayList<>(mapa.values());
    }
}
