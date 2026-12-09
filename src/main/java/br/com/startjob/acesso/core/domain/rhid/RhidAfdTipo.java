package br.com.startjob.acesso.core.domain.rhid;

/** Layout do AFD exportado pelo RHID (RhidAfdTipoEnum do legado). */
public enum RhidAfdTipo {
    PORTARIA_1510("afd", ".txt", "Portaria 1510 (afd)"),
    PORTARIA_671("afd671", ".zip", "Portaria 671 (afd671 / ZIP)");

    private final String codigoApi;
    private final String extensaoPadrao;
    private final String label;

    RhidAfdTipo(String codigoApi, String extensaoPadrao, String label) {
        this.codigoApi = codigoApi;
        this.extensaoPadrao = extensaoPadrao;
        this.label = label;
    }

    public String getCodigoApi() {
        return codigoApi;
    }

    public String getExtensaoPadrao() {
        return extensaoPadrao;
    }

    public String getLabel() {
        return label;
    }

    public static RhidAfdTipo de(String valor) {
        try {
            return valor == null ? null : valueOf(valor.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
