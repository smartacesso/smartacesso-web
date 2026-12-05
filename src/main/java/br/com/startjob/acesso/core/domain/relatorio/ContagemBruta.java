package br.com.startjob.acesso.core.domain.relatorio;

/** Linha de um GROUP BY: chave (hora, dia, equipamento ou motivo), TIPO do acesso e quantidade. */
public record ContagemBruta(String chave, String tipo, long quantidade) {
}
