package br.com.startjob.acesso.core.domain.desktop;

import br.com.startjob.acesso.core.enumeration.TipoResultadoComandoDesktop;
import lombok.Builder;

/**
 * Resultado da execução de um comando enviado ao desktop via canal {@code /ws/comando/{clienteId}}.
 */
@Builder
public record ResultadoComandoDesktop(
        TipoResultadoComandoDesktop tipo,
        String detalhe,
        String requestId,
        String action,
        String status,
        String jobId,
        Integer percent,
        String jobStatus,
        Long usuarioId
) {

    public boolean isOk() {
        return tipo == TipoResultadoComandoDesktop.OK;
    }

    public static ResultadoComandoDesktop desconectado() {
        return ResultadoComandoDesktop.builder()
                .tipo(TipoResultadoComandoDesktop.DESCONECTADO)
                .detalhe("Desktop não conectado")
                .build();
    }

    public static ResultadoComandoDesktop falha(String detalhe) {
        return ResultadoComandoDesktop.builder()
                .tipo(TipoResultadoComandoDesktop.FALHA)
                .detalhe(detalhe)
                .build();
    }
}
