package br.com.startjob.acesso.core.domain.relatorio;

/**
 * Valores de TB_ACESSO.TIPO gravados pelo Core da estação. O legado usa os mesmos textos.
 */
public enum TipoAcesso {
    /** Acesso liberado. */
    ATIVO,
    /** Acesso negado. */
    INATIVO,
    /** Liberado, mas a pessoa não passou (não girou). */
    INDEFINIDO;

    public static TipoAcesso de(String valor) {
        if (valor == null) {
            return null;
        }
        for (TipoAcesso t : values()) {
            if (t.name().equalsIgnoreCase(valor.trim())) {
                return t;
            }
        }
        return null;
    }
}
