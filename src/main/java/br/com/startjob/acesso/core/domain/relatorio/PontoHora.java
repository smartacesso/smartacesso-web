package br.com.startjob.acesso.core.domain.relatorio;

/** Acessos numa hora do dia, com a média da mesma hora nas semanas anteriores. */
public record PontoHora(int hora, long liberados, long negados, double mediaSemanas) {
}
