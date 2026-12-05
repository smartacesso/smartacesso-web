package br.com.startjob.acesso.core.domain.relatorio;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Tela inicial: o dia escolhido comparado com o mesmo dia da semana nas semanas anteriores.
 *
 * @param ultimoRegistroRecebido quando o último acesso chegou na web (DATA_CRIACAO). Estação offline
 *                               manda os acessos depois, então os números podem subir mais tarde.
 */
public record ResumoPainel(
        LocalDate data,
        int semanasComparadas,
        Indicador acessos,
        Indicador liberados,
        Indicador negados,
        Indicador naoGirou,
        Indicador pessoas,
        Indicador visitantes,
        Indicador liberacoesManuais,
        Long dentroAgora,
        List<PontoHora> porHora,
        List<Contagem> porEquipamento,
        List<Contagem> motivosNegacao,
        List<LinhaAcesso> ultimos,
        LocalDateTime ultimoRegistroRecebido
) {
    /** Valor do dia e média do mesmo dia da semana nas semanas anteriores. */
    public record Indicador(long valor, double media) {
    }
}
