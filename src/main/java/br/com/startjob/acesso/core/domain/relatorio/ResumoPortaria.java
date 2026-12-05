package br.com.startjob.acesso.core.domain.relatorio;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Portaria ao vivo.
 *
 * @param dentro        última passagem liberada nas últimas 24 h foi entrada
 * @param dentroTotal   quantas pessoas estão dentro (a lista pode vir cortada)
 * @param semSaida      entrada há mais de 24 h, sem saída depois, nos últimos {@code diasSemSaida} dias.
 *                      Não conta como dentro: em geral é saída que não passou na catraca.
 * @param naoGirou      liberados que não giraram nas últimas {@code horasNaoGirou} horas
 */
public record ResumoPortaria(
        LocalDateTime atualizadoEm,
        List<Presenca> dentro,
        long dentroTotal,
        long visitantesDentro,
        List<Presenca> semSaida,
        long semSaidaTotal,
        int diasSemSaida,
        long negadosHoje,
        List<Contagem> motivosNegacao,
        List<LinhaAcesso> ultimasNegacoes,
        long naoGirou,
        int horasNaoGirou,
        List<LinhaAcesso> ultimosNaoGirou,
        LocalDateTime ultimoRegistroRecebido
) {
}
