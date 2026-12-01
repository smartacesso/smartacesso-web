package br.com.startjob.acesso.core.domain.desktop;

import br.com.startjob.acesso.core.enumeration.TipoResultadoSyncDesktop;

/**
 * Resultado da tentativa de notificação de cadastro/facial ao desktop via WebSocket.
 */
public record ResultadoSyncDesktop(
        TipoResultadoSyncDesktop tipo,
        String detalhe
) {

    public boolean entregue() {
        return tipo == TipoResultadoSyncDesktop.OK;
    }

    public boolean desktopOffline() {
        return tipo == TipoResultadoSyncDesktop.DESCONECTADO;
    }

    /**
     * Interpreta resultado de um fluxo síncrono que aguarda confirmação facial.
     * Sem envio facial ativo, desktop offline não impede o fluxo (segue no sync periódico).
     * Com envio facial ativo, exige confirmação OK do desktop/Hikvision.
     */
    public boolean entregaOkParaFluxo(boolean clienteTemFacial) {
        if (tipo == TipoResultadoSyncDesktop.IGNORADO) {
            return true;
        }
        if (!clienteTemFacial) {
            return entregue() || desktopOffline();
        }
        return entregue();
    }

    public static ResultadoSyncDesktop ignorado() {
        return new ResultadoSyncDesktop(TipoResultadoSyncDesktop.IGNORADO, null);
    }

    public static ResultadoSyncDesktop desconectado() {
        return new ResultadoSyncDesktop(TipoResultadoSyncDesktop.DESCONECTADO, "Desktop não conectado");
    }

    public static ResultadoSyncDesktop ok() {
        return new ResultadoSyncDesktop(TipoResultadoSyncDesktop.OK, "ok");
    }

    public static ResultadoSyncDesktop falha(String detalhe) {
        return new ResultadoSyncDesktop(TipoResultadoSyncDesktop.FALHA, detalhe);
    }
}
