package br.com.startjob.acesso.core.domain.relatorio;

import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.time.LocalDateTime;

/** Pessoa com entrada em aberto: a última passagem liberada dela foi uma entrada. */
public record Presenca(
        Long idPedestre,
        String nome,
        TipoPedestre tipoPedestre,
        String matricula,
        String empresa,
        LocalDateTime entrada,
        String equipamento,
        String local,
        long minutos
) {
}
