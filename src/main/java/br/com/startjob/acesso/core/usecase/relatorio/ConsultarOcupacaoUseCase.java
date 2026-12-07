package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.CalculoOcupacao;
import br.com.startjob.acesso.core.domain.relatorio.OcupacaoDia;
import br.com.startjob.acesso.core.domain.relatorio.OcupacaoDia.HoraOcupacao;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Relatório de ocupação: quantas pessoas estavam dentro em cada hora do dia, comparado com o
 * mesmo dia da semana nas semanas anteriores.
 *
 * <p>O legado contava entradas por hora. Aqui é presença: entradas menos saídas, com quem entrou
 * no dia anterior e ainda não saiu, e sem contar entrada aberta há mais de 24 h.
 */
@Component
@RequiredArgsConstructor
public class ConsultarOcupacaoUseCase {

    static final int SEMANAS = 4;

    private final AcessoConsultaGateway acessos;
    private final ContextoRelatorio contextoRelatorio;
    private final Clock clock;

    public OcupacaoDia execute(LocalDate data, OrigemAcesso origem, Long idEmpresa) {
        return doCliente(contextoRelatorio.exigir(WebPermissao.RELATORIO_OCUPACAO_VER).idCliente(), data, origem,
                idEmpresa);
    }

    /** Sem a permissão web: para o desktop da portaria, com o cliente do JWT de estação. */
    public OcupacaoDia doCliente(Long cliente, LocalDate data, OrigemAcesso origem, Long idEmpresa) {
        if (origem == OrigemAcesso.LIBERACAO_MANUAL || origem == OrigemAcesso.NAO_IDENTIFICADO) {
            throw new BusinessException("Acesso sem pessoa não entra na ocupação.");
        }
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDate dia = data == null ? agora.toLocalDate() : data;
        if (dia.isAfter(agora.toLocalDate())) {
            throw new BusinessException("Data no futuro.");
        }
        LocalDateTime fimDia = dia.plusDays(1).atStartOfDay();
        LocalDateTime ate = agora.isBefore(fimDia) ? agora.plusMinutes(1) : fimDia;

        CalculoOcupacao.Dia doDia = calcular(cliente, dia, ate, origem, idEmpresa);

        double[] media = new double[24];
        double somaPicos = 0;
        for (int s = 1; s <= SEMANAS; s++) {
            LocalDate anterior = dia.minusWeeks(s);
            CalculoOcupacao.Dia d = calcular(cliente, anterior, anterior.plusDays(1).atStartOfDay(), origem, idEmpresa);
            for (int h = 0; h < 24; h++) {
                media[h] += valor(d.presentes()[h]) / (double) SEMANAS;
            }
            somaPicos += d.pico();
        }

        List<HoraOcupacao> horas = new ArrayList<>(24);
        long entradas = 0;
        long saidas = 0;
        for (int h = 0; h < 24; h++) {
            entradas += doDia.entradas()[h];
            saidas += doDia.saidas()[h];
            horas.add(new HoraOcupacao(h, doDia.entradas()[h], doDia.saidas()[h], doDia.presentes()[h],
                    arredondar(media[h])));
        }
        return new OcupacaoDia(dia, SEMANAS, horas, doDia.pico(), doDia.horarioPico(),
                arredondar(somaPicos / SEMANAS), doDia.pessoas(), entradas, saidas, doDia.permanenciaMedia(),
                doDia.dentroNoFim());
    }

    private CalculoOcupacao.Dia calcular(Long cliente, LocalDate dia, LocalDateTime ate, OrigemAcesso origem,
                                         Long idEmpresa) {
        LocalDateTime inicio = dia.atStartOfDay().minus(CalculoOcupacao.JANELA);
        return CalculoOcupacao.doDia(acessos.passagensLiberadas(cliente, inicio, ate, origem, idEmpresa), dia, ate);
    }

    private static int valor(Integer v) {
        return v == null ? 0 : v;
    }

    private static double arredondar(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
