package br.com.startjob.acesso.core.domain.relatorio;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Faixas de horário de cada refeição, iguais às do RelatorioPedestresController do legado, que escolhe
 * a tabela pelo nome da empresa ("ALVO" ou "RONA"). Empresa sem tabela não tem contagem.
 *
 * <p>Diferenças propositais: o legado decidia se era sexta pela primeira passagem do período (aqui é
 * por passagem) e a faixa "Café da Tarde 2 (Sexta)" ia de 990 a 959 minutos, que nunca casa; aqui é
 * 15:30 às 15:59, como diz o comentário do próprio legado.
 */
public final class FaixasRefeicao {

    public static final String FORA = "Fora do horário de refeição";

    private FaixasRefeicao() {
    }

    /** @param sexta null vale todo dia; true só sexta; false todo dia menos sexta */
    record Faixa(String refeicao, int de, int ate, Boolean sexta) {
        boolean casa(int minutos, boolean ehSexta) {
            return minutos >= de && minutos <= ate && (sexta == null || sexta == ehSexta);
        }
    }

    public record Tabela(String nome, List<Faixa> faixas) {

        /** Refeições na ordem do dia, sem repetir. */
        public List<String> refeicoes() {
            return faixas.stream().map(Faixa::refeicao).distinct().toList();
        }

        public String classificar(LocalDateTime quando) {
            int minutos = quando.getHour() * 60 + quando.getMinute();
            boolean sexta = quando.getDayOfWeek() == DayOfWeek.FRIDAY;
            return faixas.stream().filter(f -> f.casa(minutos, sexta)).map(Faixa::refeicao).findFirst().orElse(FORA);
        }
    }

    static final Tabela ALVO = new Tabela("ALVO", List.of(
            new Faixa("Café da Manhã", 390, 410, null),
            new Faixa("Almoço", 660, 780, null),
            new Faixa("Café da Tarde", 870, 900, null),
            new Faixa("Lanche Hora Extra 01", 1010, 1020, null),
            new Faixa("Lanche Hora Extra 02", 1080, 1100, null),
            new Faixa("Jantar", 1110, 1170, null),
            new Faixa("Lanche da Noite", 1350, 1360, null),
            new Faixa("Lanche Extra Noite", 0, 120, null)));

    static final Tabela RONA = new Tabela("RONA", List.of(
            new Faixa("Café da Manhã", 340, 419, null),
            new Faixa("Café da Manhã 2", 450, 600, null),
            new Faixa("Almoço", 650, 810, null),
            new Faixa("Café da Tarde (Sexta)", 865, 925, true),
            new Faixa("Café da Tarde 2 (Sexta)", 930, 959, true),
            new Faixa("Café da Tarde", 865, 985, false),
            new Faixa("Café da Tarde 2", 990, 1019, false),
            new Faixa("Lanche Hora Extra", 1080, 1100, null),
            new Faixa("Jantar", 1110, 1170, null),
            new Faixa("Lanche da Noite", 1350, 1370, null)));

    /** Tabela pelo nome da empresa, como o legado (contém "ALVO" ou "RONA"). */
    public static Optional<Tabela> daEmpresa(String nomeEmpresa) {
        if (nomeEmpresa == null) {
            return Optional.empty();
        }
        String n = nomeEmpresa.toUpperCase(Locale.ROOT);
        if (n.contains("ALVO")) {
            return Optional.of(ALVO);
        }
        if (n.contains("RONA")) {
            return Optional.of(RONA);
        }
        return Optional.empty();
    }
}
