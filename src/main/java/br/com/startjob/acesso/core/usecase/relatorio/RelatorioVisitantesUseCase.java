package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.EventoPresenca;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioVisitantes;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioVisitantes.PorDia;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioVisitantes.PorEmpresa;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioVisitantes.Recorrente;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioVisitantes.Visita;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioVisitantes.Visitante;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import br.com.startjob.acesso.core.gateway.RelatorioVisitantesGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Relatório de visitantes: visitas por período, por empresa visitada e por quem cadastrou, tempo médio de
 * permanência e quem volta mais. O CPF só aparece inteiro com a permissão de dados sensíveis.
 */
@Component
@RequiredArgsConstructor
public class RelatorioVisitantesUseCase {

    static final long MAX_DIAS = 93;
    static final int MAX_VISITAS_LISTADAS = 2_000;
    static final int MAX_RECORRENTES = 20;

    private final AcessoConsultaGateway acessos;
    private final RelatorioVisitantesGateway visitantes;
    private final ContextoRelatorio contextoRelatorio;
    private final Clock clock;

    public RelatorioVisitantes execute(LocalDate inicio, LocalDate fim, Long idEmpresaVisitada) {
        ContextoRelatorio.Contexto ctx = contextoRelatorio.exigir(WebPermissao.RELATORIO_VISITANTE_VER);
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDate ate = fim != null ? fim : agora.toLocalDate();
        LocalDate de = inicio != null ? inicio : ate.minusDays(6);
        if (de.isAfter(ate)) {
            throw new BusinessException("A data inicial precisa ser antes da final.");
        }
        if (ChronoUnit.DAYS.between(de, ate) >= MAX_DIAS) {
            throw new BusinessException("Escolha um período de até " + MAX_DIAS + " dias.");
        }
        LocalDateTime limite = ate.plusDays(1).atStartOfDay();
        if (limite.isAfter(agora)) {
            limite = agora;
        }
        boolean cpfInteiro = ctx.tem(WebPermissao.PEDESTRE_DADOS_SENSIVEIS_VER);

        List<EventoPresenca> passagens = acessos.passagensLiberadas(ctx.idCliente(), de.atStartOfDay(),
                ate.plusDays(1).atStartOfDay(), OrigemAcesso.VISITANTE, null);
        List<Aberta> brutas = visitas(passagens);
        Map<Long, Visitante> dados = visitantes.visitantes(ctx.idCliente(),
                        brutas.stream().map(Aberta::idPedestre).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Visitante::id, Function.identity()));

        List<Visita> todas = new ArrayList<>();
        long semSaida = 0;
        for (Aberta b : brutas) {
            Visitante v = dados.get(b.idPedestre());
            if (v == null || (idEmpresaVisitada != null && !idEmpresaVisitada.equals(v.idEmpresaVisitada()))) {
                continue;
            }
            Long minutos = b.saida() == null ? null : Duration.between(b.entrada(), b.saida()).toMinutes();
            if (b.saida() == null) {
                semSaida++;
            }
            todas.add(new Visita(v.id(), v.nome(), documento(v.cpf(), cpfInteiro), v.empresaVisitada(),
                    v.cadastradoPor(), b.entrada(), b.saida(), minutos));
        }
        todas.sort(Comparator.comparing(Visita::entrada).reversed());

        return new RelatorioVisitantes(de, ate, todas.size(),
                todas.stream().map(Visita::idPedestre).distinct().count(), media(todas), semSaida,
                porEmpresa(todas, dados), porDia(todas), recorrentes(todas),
                todas.size() > MAX_VISITAS_LISTADAS ? todas.subList(0, MAX_VISITAS_LISTADAS) : todas,
                todas.size() > MAX_VISITAS_LISTADAS);
    }

    record Aberta(Long idPedestre, LocalDateTime entrada, LocalDateTime saida) {
    }

    /** Entrada abre, a saída seguinte da mesma pessoa fecha; saída sem entrada é ignorada. */
    static List<Aberta> visitas(List<EventoPresenca> passagens) {
        Map<Long, LocalDateTime> abertas = new HashMap<>();
        List<Aberta> r = new ArrayList<>();
        for (EventoPresenca p : passagens) {
            if (p.idPedestre() == null || p.data() == null) {
                continue;
            }
            if (p.entrada()) {
                LocalDateTime anterior = abertas.put(p.idPedestre(), p.data());
                if (anterior != null) {
                    r.add(new Aberta(p.idPedestre(), anterior, null));
                }
            } else if (p.saida()) {
                LocalDateTime entrada = abertas.remove(p.idPedestre());
                if (entrada != null) {
                    r.add(new Aberta(p.idPedestre(), entrada, p.data()));
                }
            }
        }
        abertas.forEach((id, entrada) -> r.add(new Aberta(id, entrada, null)));
        return r;
    }

    private static Long media(List<Visita> visitas) {
        var fechadas = visitas.stream().map(Visita::minutos).filter(Objects::nonNull).toList();
        return fechadas.isEmpty() ? null
                : Math.round(fechadas.stream().mapToLong(Long::longValue).average().orElse(0));
    }

    private static List<PorEmpresa> porEmpresa(List<Visita> visitas, Map<Long, Visitante> dados) {
        Map<String, List<Visita>> grupos = new LinkedHashMap<>();
        for (Visita v : visitas) {
            grupos.computeIfAbsent(v.empresaVisitada() == null ? "" : v.empresaVisitada(), k -> new ArrayList<>())
                    .add(v);
        }
        return grupos.entrySet().stream()
                .map(e -> {
                    Visitante um = dados.get(e.getValue().getFirst().idPedestre());
                    return new PorEmpresa(um == null ? null : um.idEmpresaVisitada(),
                            e.getKey().isEmpty() ? "Sem empresa visitada" : e.getKey(), e.getValue().size(),
                            e.getValue().stream().map(Visita::idPedestre).distinct().count(), media(e.getValue()));
                })
                .sorted(Comparator.comparingLong(PorEmpresa::visitas).reversed())
                .toList();
    }

    private static List<PorDia> porDia(List<Visita> visitas) {
        Map<LocalDate, Long> dias = new TreeMap<>();
        visitas.forEach(v -> dias.merge(v.entrada().toLocalDate(), 1L, Long::sum));
        return dias.entrySet().stream().map(e -> new PorDia(e.getKey(), e.getValue())).toList();
    }

    private static List<Recorrente> recorrentes(List<Visita> visitas) {
        Map<Long, List<Visita>> porPessoa = visitas.stream().collect(Collectors.groupingBy(Visita::idPedestre));
        return porPessoa.values().stream()
                .filter(l -> l.size() > 1)
                .map(l -> new Recorrente(l.getFirst().idPedestre(), l.getFirst().nome(), l.getFirst().documento(),
                        l.size(), l.stream().map(Visita::entrada).max(Comparator.naturalOrder()).orElse(null)))
                .sorted(Comparator.comparingLong(Recorrente::visitas).reversed()
                        .thenComparing(r -> r.nome() == null ? "" : r.nome()))
                .limit(MAX_RECORRENTES)
                .toList();
    }

    /** CPF com os 3 primeiros e os 2 últimos dígitos, sem a permissão de dados sensíveis. */
    static String documento(String cpf, boolean inteiro) {
        if (cpf == null || cpf.isBlank()) {
            return null;
        }
        String d = cpf.replaceAll("\\D", "");
        if (inteiro || d.length() != 11) {
            return inteiro ? cpf : null;
        }
        return d.substring(0, 3) + ".***.***-" + d.substring(9);
    }
}
