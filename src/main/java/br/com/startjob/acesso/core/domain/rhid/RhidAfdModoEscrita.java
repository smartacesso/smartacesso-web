package br.com.startjob.acesso.core.domain.rhid;

/** Gravação do AFD em disco: substituir ou anexar (só no layout 1510). */
public enum RhidAfdModoEscrita {
    SOBRESCREVER("Sobrescrever (novo arquivo)"),
    ACUMULAR("Acumular (append)");

    private final String label;

    RhidAfdModoEscrita(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static RhidAfdModoEscrita de(String valor) {
        try {
            return valor == null ? null : valueOf(valor.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
