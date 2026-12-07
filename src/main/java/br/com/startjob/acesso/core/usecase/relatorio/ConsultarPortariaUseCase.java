package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.CalculoOcupacao;
import br.com.startjob.acesso.core.domain.relatorio.Contagem;
import br.com.startjob.acesso.core.domain.relatorio.EventoPresenca;
import br.com.startjob.acesso.core.domain.relatorio.FiltroAcessos;
import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.domain.relatorio.Presenca;
import br.com.startjob.acesso.core.domain.relatorio.ResumoPortaria;
import br.com.startjob.acesso.core.domain.relatorio.TipoAcesso;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Portaria ao vivo: quem está dentro, entradas sem saída, negações de hoje e "não girou".
 * Mesma regra de presença do painel ({@link CalculoOcupacao}).
 */
@Component
@RequiredArgsConstructor
public class ConsultarPortariaUseCase {

    static final int DIAS_SEM_SAIDA = 7;
    static final int HORAS_NAO_GIROU = 12;
    static final int MAX_DENTRO = 5000;
    static final int MAX_SEM_SAIDA = 200;
    private static final int TOP_MOTIVOS = 6;
    private static final int ULTIMAS = 15;

    private final AcessoConsultaGateway acessos;
    private final ContextoRelatorio contextoRelatorio;
    private final Clock clock;

    public ResumoPortaria execute() {
        return resumo(contextoRelatorio.exigir(WebPermissao.RELATORIO_PORTARIA_VER).idCliente());
    }

    /** Sem a permissão web: para o desktop da portaria, com o cliente do JWT de estação. */
    public ResumoPortaria resumo(Long cliente) {
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDateTime ate = agora.plusMinutes(1);

        List<EventoPresenca> passagens = acessos.passagensLiberadas(cliente, ate.minusDays(DIAS_SEM_SAIDA), ate);
        List<EventoPresenca> dentro = maisRecentesPrimeiro(CalculoOcupacao.dentro(passagens, ate));
        List<EventoPresenca> semSaida = maisRecentesPrimeiro(CalculoOcupacao.semSaida(passagens, ate));

        List<Presenca> listaDentro = detalhar(cliente, dentro.stream().limit(MAX_DENTRO).toList(), agora);
        List<Presenca> listaSemSaida = detalhar(cliente, semSaida.stream().limit(MAX_SEM_SAIDA).toList(), agora);
        long visitantes = listaDentro.stream().filter(p -> TipoPedestre.VISITANTE.equals(p.tipoPedestre())).count();

        FiltroAcessos negadosHoje = new FiltroAcessos(cliente, agora.toLocalDate().atStartOfDay(), ate,
                TipoAcesso.INATIVO, null, null, null, null, null);
        List<Contagem> motivos = ConsultarPainelUseCase.agruparPorChave(
                        acessos.contarPorRazao(negadosHoje), "Sem motivo informado")
                .stream().sorted(Comparator.comparingLong(Contagem::total).reversed())
                .limit(TOP_MOTIVOS).toList();

        FiltroAcessos naoGirou = new FiltroAcessos(cliente, agora.minusHours(HORAS_NAO_GIROU), ate,
                TipoAcesso.INDEFINIDO, null, null, null, null, null);

        return new ResumoPortaria(
                agora,
                listaDentro,
                dentro.size(),
                visitantes,
                listaSemSaida,
                semSaida.size(),
                DIAS_SEM_SAIDA,
                acessos.contar(negadosHoje),
                motivos,
                acessos.buscar(negadosHoje, PageRequest.of(0, ULTIMAS)).getContent(),
                acessos.contar(naoGirou),
                HORAS_NAO_GIROU,
                acessos.buscar(naoGirou, PageRequest.of(0, ULTIMAS)).getContent(),
                acessos.ultimoRegistroRecebido(cliente).orElse(null));
    }

    private static List<EventoPresenca> maisRecentesPrimeiro(List<EventoPresenca> eventos) {
        return eventos.stream().sorted(Comparator.comparing(EventoPresenca::data).reversed()).toList();
    }

    /** Busca nome, empresa e equipamento das entradas, mantendo a ordem dos eventos. */
    private List<Presenca> detalhar(Long cliente, List<EventoPresenca> eventos, LocalDateTime agora) {
        Map<Long, LinhaAcesso> linhas = acessos.linhasPorId(cliente,
                        eventos.stream().map(EventoPresenca::idAcesso).toList())
                .stream().collect(Collectors.toMap(LinhaAcesso::id, Function.identity(), (a, b) -> a));
        return eventos.stream()
                .map(e -> {
                    LinhaAcesso l = linhas.get(e.idAcesso());
                    long minutos = Math.max(0, Duration.between(e.data(), agora).toMinutes());
                    return l == null
                            ? new Presenca(e.idPedestre(), null, null, null, null, e.data(), null, null, minutos)
                            : new Presenca(e.idPedestre(), l.nome(), l.tipoPedestre(), l.matricula(), l.empresa(),
                            e.data(), l.equipamento(), l.local(), minutos);
                })
                .toList();
    }
}
