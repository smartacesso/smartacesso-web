package br.com.startjob.acesso.core.domain.relatorio;

/**
 * Quem gerou o acesso.
 *
 * <p>Acesso sem pedestre tem duas origens. Negado, é cartão, digital ou face que a estação não
 * reconheceu (o Core grava assim). Liberado, é liberação manual do operador. O legado chama os dois de
 * liberação manual; aqui eles ficam separados.
 */
public enum OrigemAcesso {
    PEDESTRE,
    VISITANTE,
    LIBERACAO_MANUAL,
    NAO_IDENTIFICADO;

    public static OrigemAcesso de(Long idPedestre, boolean visitante, String tipo) {
        if (idPedestre == null) {
            return "INATIVO".equals(tipo) ? NAO_IDENTIFICADO : LIBERACAO_MANUAL;
        }
        return visitante ? VISITANTE : PEDESTRE;
    }
}
