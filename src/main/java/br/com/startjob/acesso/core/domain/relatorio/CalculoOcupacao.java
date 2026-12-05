package br.com.startjob.acesso.core.domain.relatorio;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Presença a partir das passagens liberadas. Regra única para painel, portaria e ocupação:
 * a pessoa está dentro se a última passagem liberada dela foi uma entrada há menos de 24 h.
 * Entrada repetida sem saída mantém a pessoa dentro (vale a mais recente). Saída sem entrada
 * conhecida é ignorada. Depois de 24 h sem saída a entrada deixa de contar como presença.
 */
public final class CalculoOcupacao {

    public static final Duration JANELA = Duration.ofHours(24);

    private CalculoOcupacao() {
    }

    /** Última passagem de cada pessoa até o momento (exclusive), em ordem de data. */
    public static Map<Long, EventoPresenca> ultimaPassagem(List<EventoPresenca> passagens, LocalDateTime ate) {
        Map<Long, EventoPresenca> ultima = new LinkedHashMap<>();
        for (EventoPresenca e : passagens) {
            if (e.idPedestre() == null || !e.data().isBefore(ate)) {
                continue;
            }
            ultima.remove(e.idPedestre());
            ultima.put(e.idPedestre(), e);
        }
        return ultima;
    }

    /** Entradas em aberto que ainda contam como presença no momento. */
    public static List<EventoPresenca> dentro(List<EventoPresenca> passagens, LocalDateTime momento) {
        LocalDateTime limite = momento.minus(JANELA);
        return ultimaPassagem(passagens, momento).values().stream()
                .filter(EventoPresenca::entrada)
                .filter(e -> e.data().isAfter(limite))
                .toList();
    }

    /** Entradas em aberto há mais de 24 h: em geral, saída que não passou na catraca. */
    public static List<EventoPresenca> semSaida(List<EventoPresenca> passagens, LocalDateTime momento) {
        LocalDateTime limite = momento.minus(JANELA);
        return ultimaPassagem(passagens, momento).values().stream()
                .filter(EventoPresenca::entrada)
                .filter(e -> !e.data().isAfter(limite))
                .toList();
    }

    /** Resultado do dia, sem a comparação com outras semanas. */
    public record Dia(int[] entradas, int[] saidas, Integer[] presentes, int pico, LocalDateTime horarioPico,
                      long pessoas, Long permanenciaMedia, int dentroNoFim) {
    }

    /**
     * Ocupação hora a hora.
     *
     * @param passagens passagens liberadas em ordem de data, desde 24 h antes do dia
     * @param ate       fim do cálculo: fim do dia, ou agora quando o dia é hoje
     */
    public static Dia doDia(List<EventoPresenca> passagens, LocalDate dia, LocalDateTime ate) {
        LocalDateTime inicio = dia.atStartOfDay();
        LocalDateTime fimDia = dia.plusDays(1).atStartOfDay();
        LocalDateTime fim = ate.isBefore(fimDia) ? ate : fimDia;

        Estado estado = new Estado();
        int[] entradas = new int[24];
        int[] saidas = new int[24];
        Integer[] presentes = new Integer[24];
        Set<Long> pessoas = new HashSet<>();
        long somaPermanencia = 0;
        int qtdPermanencia = 0;
        int pico = 0;
        LocalDateTime horarioPico = null;

        int i = 0;
        // Passagens antes do dia só montam quem já estava dentro à meia-noite.
        while (i < passagens.size() && passagens.get(i).data().isBefore(inicio)) {
            estado.aplicar(passagens.get(i));
            i++;
        }
        for (int h = 0; h < 24; h++) {
            LocalDateTime inicioHora = inicio.plusHours(h);
            if (!inicioHora.isBefore(fim)) {
                break;
            }
            LocalDateTime fimHora = inicioHora.plusHours(1);
            if (fimHora.isAfter(fim)) {
                fimHora = fim;
            }
            estado.expirarAte(inicioHora);
            int maximo = estado.dentro();
            if (maximo > pico) {
                pico = maximo;
                horarioPico = inicioHora;
            }
            while (i < passagens.size() && passagens.get(i).data().isBefore(fimHora)) {
                EventoPresenca e = passagens.get(i++);
                if (e.idPedestre() == null) {
                    continue;
                }
                LocalDateTime entradaAnterior = estado.entradaDe(e.idPedestre(), e.data());
                estado.aplicar(e);
                if (e.entrada()) {
                    entradas[h]++;
                    pessoas.add(e.idPedestre());
                } else if (e.saida()) {
                    saidas[h]++;
                    if (entradaAnterior != null) {
                        somaPermanencia += Duration.between(entradaAnterior, e.data()).toMinutes();
                        qtdPermanencia++;
                    }
                }
                int agora = estado.dentro();
                if (agora > maximo) {
                    maximo = agora;
                }
                if (agora > pico) {
                    pico = agora;
                    horarioPico = e.data();
                }
            }
            presentes[h] = maximo;
        }
        estado.expirarAte(fim);
        Long permanencia = qtdPermanencia == 0 ? null : Math.round(somaPermanencia / (double) qtdPermanencia);
        return new Dia(entradas, saidas, presentes, pico, pico == 0 ? null : horarioPico, pessoas.size(),
                permanencia, estado.dentro());
    }

    /** Quem está dentro, com expiração das entradas que passaram de 24 h. */
    private static final class Estado {
        private final Map<Long, LocalDateTime> entradas = new HashMap<>();
        private final PriorityQueue<Expira> fila = new PriorityQueue<>();

        private record Expira(LocalDateTime quando, Long idPedestre, LocalDateTime entrada)
                implements Comparable<Expira> {
            @Override
            public int compareTo(Expira o) {
                return quando.compareTo(o.quando);
            }
        }

        int dentro() {
            return entradas.size();
        }

        /** Entrada em aberto da pessoa no momento, já descontando a que passou de 24 h. */
        LocalDateTime entradaDe(Long idPedestre, LocalDateTime momento) {
            expirarAte(momento);
            return entradas.get(idPedestre);
        }

        void aplicar(EventoPresenca e) {
            if (e.idPedestre() == null) {
                return;
            }
            expirarAte(e.data());
            if (e.entrada()) {
                entradas.put(e.idPedestre(), e.data());
                fila.add(new Expira(e.data().plus(JANELA), e.idPedestre(), e.data()));
            } else if (e.saida()) {
                entradas.remove(e.idPedestre());
            }
        }

        void expirarAte(LocalDateTime momento) {
            while (!fila.isEmpty() && !fila.peek().quando().isAfter(momento)) {
                Expira x = fila.poll();
                if (x.entrada().equals(entradas.get(x.idPedestre()))) {
                    entradas.remove(x.idPedestre());
                }
            }
        }
    }
}
