package br.com.startjob.acesso.core.domain.relatorio;

import java.time.LocalDateTime;

/**
 * Filtro do relatório de acessos. Período é [inicio, fim). Campos nulos não filtram.
 */
public record FiltroAcessos(
        Long idCliente,
        LocalDateTime inicio,
        LocalDateTime fim,
        TipoAcesso tipo,
        String sentido,
        String equipamento,
        OrigemAcesso origem,
        Long idEmpresa,
        String nome
) {
    public FiltroAcessos comCliente(Long cliente) {
        return new FiltroAcessos(cliente, inicio, fim, tipo, sentido, equipamento, origem, idEmpresa, nome);
    }
}
