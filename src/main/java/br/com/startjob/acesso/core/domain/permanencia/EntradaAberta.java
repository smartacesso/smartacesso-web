package br.com.startjob.acesso.core.domain.permanencia;

import java.time.LocalDateTime;

/** Última entrada liberada de uma pessoa, sem saída depois dela. */
public record EntradaAberta(Long idAcesso, Long idPedestre, String nome, LocalDateTime data) {
}
