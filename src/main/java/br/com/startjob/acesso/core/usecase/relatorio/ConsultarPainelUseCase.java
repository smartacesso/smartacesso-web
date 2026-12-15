package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.Contagem;
import br.com.startjob.acesso.core.domain.relatorio.ContagemBruta;
import br.com.startjob.acesso.core.domain.relatorio.CalculoOcupacao;
import br.com.startjob.acesso.core.domain.relatorio.FiltroAcessos;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.domain.relatorio.PontoHora;
import br.com.startjob.acesso.core.domain.relatorio.ResumoPainel;
import br.com.startjob.acesso.core.domain.relatorio.ResumoPainel.Indicador;
import br.com.startjob.acesso.core.domain.relatorio.TipoAcesso;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tela inicial da web: o dia escolhido comparado com o mesmo dia da semana nas semanas anteriores.
 *
 * <p>Para o dia de hoje, os indicadores comparam com as semanas anteriores <b>até o mesmo horário</b>,
 * senão a manhã de hoje sempre pareceria abaixo da média de um dia inteiro. O gráfico por hora
 * mostra a média do dia inteiro.
 */
@Component
@RequiredArgsConstructor
public class ConsultarPainelUseCase {

    static final int SEMANAS = 4;
    private static final int TOP_EQUIPAMENTOS = 8;
    private static final int TOP_MOTIVOS = 6;
    private static final int ULTIMOS = 8;

    private final AcessoConsultaGateway acessos;
    private final ContextoRelatorio contextoRelatorio;
    private final Clock clock;
    private final NomesDeEquipamento nomesDeEquipamento;

    public ResumoPainel execute(LocalDate data) {
        Long cliente = contextoRelatorio.exigir(
                WebPermissao.RELATORIO_PEDESTRE_VER, WebPermissao.RELATORIO_OCUPACAO_VER).idCliente();

        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDate dia = data == null ? agora.toLocalDate() : data;
        if (dia.isAfter(agora.toLocalDate())) {
            throw new BusinessException("Data no futuro.");
        }
        boolean hoje = dia.equals(agora.toLocalDate());
        LocalTime corte = hoje ? agora.toLocalTime() : null;

        // Dia escolhido
        FiltroAcessos doDia = filtroDoDia(cliente, dia, null);
        List<ContagemBruta> horasDoDia = acessos.contarPorHora(doDia);
        Contagem totalDia = somar(horasDoDia, Integer.MAX_VALUE);
        long pessoasDia = acessos.contarPessoas(comTipo(doDia, TipoAcesso.ATIVO));
        long visitantesDia = acessos.contarPessoas(comOrigem(comTipo(doDia, TipoAcesso.ATIVO), OrigemAcesso.VISITANTE));
        long manuaisDia = acessos.contar(comOrigem(doDia, OrigemAcesso.LIBERACAO_MANUAL));

        // Mesmo dia da semana nas semanas anteriores
        double[] mediaPorHora = new double[24];
        double acessosAnt = 0, liberadosAnt = 0, negadosAnt = 0, naoGirouAnt = 0;
        double pessoasAnt = 0, visitantesAnt = 0, manuaisAnt = 0;
        int horaCorte = corte == null ? Integer.MAX_VALUE : corte.getHour();
        for (int s = 1; s <= SEMANAS; s++) {
            LocalDate anterior = dia.minusWeeks(s);
            List<ContagemBruta> horas = acessos.contarPorHora(filtroDoDia(cliente, anterior, null));
            for (ContagemBruta c : horas) {
                int h = Integer.parseInt(c.chave());
                mediaPorHora[h] += c.quantidade() / (double) SEMANAS;
            }
            Contagem ate = somar(horas, horaCorte);
            acessosAnt += ate.total();
            liberadosAnt += ate.liberados();
            negadosAnt += ate.negados();
            naoGirouAnt += ate.naoGirou();

            FiltroAcessos ateCorte = filtroDoDia(cliente, anterior, corte);
            pessoasAnt += acessos.contarPessoas(comTipo(ateCorte, TipoAcesso.ATIVO));
            visitantesAnt += acessos.contarPessoas(comOrigem(comTipo(ateCorte, TipoAcesso.ATIVO), OrigemAcesso.VISITANTE));
            manuaisAnt += acessos.contar(comOrigem(ateCorte, OrigemAcesso.LIBERACAO_MANUAL));
        }

        Map<Integer, Contagem> porHoraDia = new HashMap<>();
        for (ContagemBruta c : horasDoDia) {
            int h = Integer.parseInt(c.chave());
            porHoraDia.merge(h, Contagem.vazia(c.chave()).somar(TipoAcesso.de(c.tipo()), c.quantidade()),
                    (a, b) -> new Contagem(a.chave(), a.liberados() + b.liberados(),
                            a.negados() + b.negados(), a.naoGirou() + b.naoGirou()));
        }
        List<PontoHora> porHora = new java.util.ArrayList<>(24);
        for (int h = 0; h < 24; h++) {
            Contagem c = porHoraDia.getOrDefault(h, Contagem.vazia(String.valueOf(h)));
            porHora.add(new PontoHora(h, c.liberados() + c.naoGirou(), c.negados(), arredondar(mediaPorHora[h])));
        }

        Map<String, String> nomesEquip = nomesDeEquipamento.doCliente(cliente);
        List<Contagem> porEquipamento = NomesDeEquipamento.renomearContagens(nomesEquip,
                        agruparPorChave(acessos.contarPorEquipamento(doDia), "Sem equipamento"))
                .stream().sorted(Comparator.comparingLong(Contagem::total).reversed())
                .limit(TOP_EQUIPAMENTOS).toList();
        List<Contagem> motivos = agruparPorChave(
                acessos.contarPorRazao(comTipo(doDia, TipoAcesso.INATIVO)), "Sem motivo informado")
                .stream().sorted(Comparator.comparingLong(Contagem::total).reversed())
                .limit(TOP_MOTIVOS).toList();

        return new ResumoPainel(
                dia,
                SEMANAS,
                new Indicador(totalDia.total(), media(acessosAnt)),
                new Indicador(totalDia.liberados(), media(liberadosAnt)),
                new Indicador(totalDia.negados(), media(negadosAnt)),
                new Indicador(totalDia.naoGirou(), media(naoGirouAnt)),
                new Indicador(pessoasDia, media(pessoasAnt)),
                new Indicador(visitantesDia, media(visitantesAnt)),
                new Indicador(manuaisDia, media(manuaisAnt)),
                hoje ? dentroAgora(cliente, agora) : null,
                porHora,
                porEquipamento,
                motivos,
                acessos.buscar(doDia, PageRequest.of(0, ULTIMOS)).getContent().stream()
                        .map(l -> NomesDeEquipamento.renomear(nomesEquip, l)).toList(),
                acessos.ultimoRegistroRecebido(cliente).orElse(null));
    }

    /**
     * Pessoas cuja última passagem liberada nas últimas 24 h foi uma entrada. Quem entrou antes disso
     * e não registrou saída não aparece, para não contar para sempre quem saiu sem passar na catraca.
     */
    private Long dentroAgora(Long cliente, LocalDateTime agora) {
        LocalDateTime ate = agora.plusMinutes(1);
        return (long) CalculoOcupacao.dentro(
                acessos.passagensLiberadas(cliente, ate.minus(CalculoOcupacao.JANELA), ate), ate).size();
    }

    private static FiltroAcessos filtroDoDia(Long cliente, LocalDate dia, LocalTime corte) {
        LocalDateTime fim = corte == null ? dia.plusDays(1).atStartOfDay() : dia.atTime(corte);
        return new FiltroAcessos(cliente, dia.atStartOfDay(), fim, null, null, null, null, null, null);
    }

    private static FiltroAcessos comTipo(FiltroAcessos f, TipoAcesso tipo) {
        return new FiltroAcessos(f.idCliente(), f.inicio(), f.fim(), tipo, f.sentido(), f.equipamento(),
                f.origem(), f.idEmpresa(), f.nome());
    }

    private static FiltroAcessos comOrigem(FiltroAcessos f, OrigemAcesso origem) {
        return new FiltroAcessos(f.idCliente(), f.inicio(), f.fim(), f.tipo(), f.sentido(), f.equipamento(),
                origem, f.idEmpresa(), f.nome());
    }

    /** Soma as contagens por hora até a hora de corte (inclusive). */
    private static Contagem somar(List<ContagemBruta> horas, int ateHora) {
        Contagem total = Contagem.vazia("total");
        for (ContagemBruta c : horas) {
            if (Integer.parseInt(c.chave()) <= ateHora) {
                total = total.somar(TipoAcesso.de(c.tipo()), c.quantidade());
            }
        }
        return total;
    }

    static List<Contagem> agruparPorChave(List<ContagemBruta> brutas, String semChave) {
        Map<String, Contagem> mapa = new LinkedHashMap<>();
        for (ContagemBruta c : brutas) {
            String chave = c.chave() == null || c.chave().isBlank() ? semChave : c.chave();
            mapa.put(chave, mapa.getOrDefault(chave, Contagem.vazia(chave)).somar(TipoAcesso.de(c.tipo()), c.quantidade()));
        }
        return List.copyOf(mapa.values());
    }

    private static double media(double soma) {
        return arredondar(soma / SEMANAS);
    }

    private static double arredondar(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
