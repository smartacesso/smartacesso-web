package br.com.startjob.acesso.core.domain.rhid;

/** Funcionário sem nomeDominio: ignorar ou mandar a todos os domínios (RhidSemDominioAcaoEnum do legado). */
public enum RhidSemDominioAcao {
    IGNORAR("Ignorar funcionário"),
    ENVIAR_TODOS("Enviar para todos os domínios");

    private final String label;

    RhidSemDominioAcao(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static RhidSemDominioAcao de(String valor) {
        try {
            return valor == null ? null : valueOf(valor.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
