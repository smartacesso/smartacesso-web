package br.com.startjob.acesso.core.domain.relatorio;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tempo dentro por pessoa, com a mesma regra do RelatorioPermanenciaController do legado: a primeira
 * entrada abre o período (entrada repetida é ignorada), a saída fecha, saída sem entrada é ignorada e
 * entrada sem saída conta até {@code limite}.
 *
 * <p>Diferença proposital: o legado somava minutos ao total em segundos para a entrada sem saída
 * (unidade errada). Aqui tudo é em minutos.
 */
public final class CalculoPermanencia {

    private CalculoPermanencia() {
    }

    /** @param semSaida entradas que ficaram abertas e foram contadas até o limite */
    public record Tempo(long minutos, int semSaida) {
    }

    /** @param passagens liberadas, em ordem de data */
    public static Map<Long, Tempo> porPessoa(List<EventoPresenca> passagens, LocalDateTime limite) {
        Map<Long, Long> segundos = new LinkedHashMap<>();
        Map<Long, LocalDateTime> abertas = new HashMap<>();
        Map<Long, Integer> semSaida = new HashMap<>();
        for (EventoPresenca p : passagens) {
            if (p.idPedestre() == null || p.data() == null) {
                continue;
            }
            segundos.putIfAbsent(p.idPedestre(), 0L);
            if (p.entrada()) {
                abertas.putIfAbsent(p.idPedestre(), p.data());
            } else if (p.saida()) {
                LocalDateTime aberta = abertas.remove(p.idPedestre());
                if (aberta != null && aberta.isBefore(p.data())) {
                    segundos.merge(p.idPedestre(), Duration.between(aberta, p.data()).toSeconds(), Long::sum);
                }
            }
        }
        abertas.forEach((id, aberta) -> {
            if (aberta.isBefore(limite)) {
                segundos.merge(id, Duration.between(aberta, limite).toSeconds(), Long::sum);
            }
            semSaida.merge(id, 1, Integer::sum);
        });
        Map<Long, Tempo> resultado = new LinkedHashMap<>();
        segundos.forEach((id, s) -> resultado.put(id, new Tempo(s / 60, semSaida.getOrDefault(id, 0))));
        return resultado;
    }
}
