package br.com.startjob.acesso.core.domain.relatorio;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Visitas no período: cada entrada liberada de visitante abre uma visita e a saída seguinte fecha.
 * Tempo médio só com visitas fechadas.
 */
public record RelatorioVisitantes(LocalDate inicio, LocalDate fim, long totalVisitas, long visitantesDistintos,
                                  Long tempoMedioMinutos, long semSaida, List<PorEmpresa> porEmpresa,
                                  List<PorDia> porDia, List<Recorrente> recorrentes, List<Visita> visitas,
                                  boolean listaCortada) {

    public record PorEmpresa(Long idEmpresa, String empresa, long visitas, long visitantes, Long tempoMedioMinutos) {
    }

    public record PorDia(LocalDate dia, long visitas) {
    }

    public record Recorrente(Long idPedestre, String nome, String documento, long visitas, LocalDateTime ultimaVisita) {
    }

    /** @param saida nula quando ainda não saiu (ou a saída não foi registrada) */
    public record Visita(Long idPedestre, String nome, String documento, String empresaVisitada,
                         String cadastradoPor, LocalDateTime entrada, LocalDateTime saida, Long minutos) {
    }

    /** Dados do visitante para o relatório. */
    public record Visitante(Long id, String nome, String cpf, Long idEmpresaVisitada, String empresaVisitada,
                            String cadastradoPor) {
    }
}
