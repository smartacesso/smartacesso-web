package br.com.startjob.acesso.core.domain.estacao;

import java.util.regex.Pattern;

/** Versão do instalador da estação: números separados por ponto (ex.: 1.0.40). */
public final class VersaoPacote {

    private static final Pattern FORMATO = Pattern.compile("\\d{1,4}(\\.\\d{1,4}){1,3}");

    private VersaoPacote() {
    }

    public static boolean valida(String v) {
        return v != null && FORMATO.matcher(v.trim()).matches();
    }

    /** Negativo se a for menor que b. Versão ausente ou inválida conta como a menor de todas. */
    public static int comparar(String a, String b) {
        boolean va = valida(a);
        boolean vb = valida(b);
        if (!va || !vb) {
            return Boolean.compare(va, vb);
        }
        String[] pa = a.trim().split("\\.");
        String[] pb = b.trim().split("\\.");
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            int x = i < pa.length ? Integer.parseInt(pa[i]) : 0;
            int y = i < pb.length ? Integer.parseInt(pb[i]) : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
    }
}
