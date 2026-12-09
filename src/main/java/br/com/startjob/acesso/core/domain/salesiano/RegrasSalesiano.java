package br.com.startjob.acesso.core.domain.salesiano;

import java.text.Normalizer;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Regras do ImportarSalesianoTask do legado (TipoTotvsEdu, PermissoesEduTotvs, OrigemStatusTotvs, CpfUtils).
 */
public final class RegrasSalesiano {

    /** Origem (tabela RM) → tipo da pessoa, que vira o departamento. */
    private static final Map<String, String> TIPO_POR_ORIGEM = Map.of(
            "ALUNO", "ALUNO",
            "FOLHA", "FUNCIONARIO",
            "RESPONSAVEL_MAE", "RESPONSAVEL",
            "RESPONSAVEL_PAI", "RESPONSAVEL",
            "RESPONSAVEL_TEMPORARIO", "RESPONSAVEL TEMPORARIO",
            "RESPONSAVEL_FINANCEIRO", "RESPONSAVEL");

    /** Sufixo da matrícula do responsável (matrícula do aluno + código), para não colidir com a do aluno. */
    private static final Map<String, Integer> CODIGO_RESPONSAVEL = Map.of(
            "RESPONSAVEL_MAE", 3,
            "RESPONSAVEL_PAI", 4,
            "RESPONSAVEL_TEMPORARIO", 5,
            "RESPONSAVEL_FINANCEIRO", 6);

    /** Situações do TOTVS que liberam o acesso; as demais inativam a pessoa. */
    private static final Set<String> LIBERADOS = Set.of("177", "180", "181", "182", "183", "184", "222", "236", "A");

    private static final Set<String> IGNORAR_UNIDADE = Set.of("colegio", "colégio", "salesiano", "santa", "sao", "dom");

    private RegrasSalesiano() {
    }

    /** Tipo da pessoa pela origem, ou nulo se a origem for desconhecida. */
    public static String tipo(String origem) {
        if (origem == null) {
            return null;
        }
        return TIPO_POR_ORIGEM.get(origem.trim().toUpperCase());
    }

    public static boolean responsavel(String tipo) {
        return tipo != null && tipo.toUpperCase().contains("RESPONSAVEL");
    }

    public static boolean permitido(String codStatus) {
        return codStatus != null && LIBERADOS.contains(codStatus.trim().toUpperCase());
    }

    /** Matrícula gravada: a do aluno/funcionário como veio; a do responsável com o código da origem no fim. */
    public static String matricula(CadastroEducacional c, boolean responsavel) {
        if (!responsavel) {
            return c.matricula();
        }
        Integer codigo = c.origem() == null ? null : CODIGO_RESPONSAVEL.get(c.origem().trim().toUpperCase());
        if (codigo == null) {
            throw new IllegalArgumentException("Origem de responsável inválida: " + c.origem());
        }
        return (c.matricula() == null ? "" : c.matricula()) + codigo;
    }

    /** CPF com 11 dígitos (corta à esquerda o que passar, completa com zeros), ou nulo sem dígitos. */
    public static String cpf(String cpf) {
        if (cpf == null) {
            return null;
        }
        String n = cpf.replaceAll("\\D", "");
        if (n.isEmpty()) {
            return null;
        }
        if (n.length() > 11) {
            return n.substring(n.length() - 11);
        }
        return "0".repeat(11 - n.length()) + n;
    }

    /** Número sem zeros à esquerda (cartão de acesso), "0" se vazio. */
    public static String numero(String valor) {
        if (valor == null) {
            return "0";
        }
        String n = valor.replaceAll("\\D", "").replaceFirst("^0+(?=.)", "");
        return n.isEmpty() ? "0" : n;
    }

    /** Unidade organizacional do cliente criado: nome da coligada + primeira palavra útil da filial. */
    public static String unidade(String nomeColigada, String nomeFilial) {
        String base = nomeColigada == null ? "" : nomeColigada;
        String filial = nomeFilial == null ? "" : nomeFilial.trim().replaceAll("\\s+", "");
        return base + palavraDaFilial(filial);
    }

    static String palavraDaFilial(String nomeFilial) {
        if (nomeFilial == null || nomeFilial.isEmpty()) {
            return "";
        }
        String[] partes = nomeFilial.split("-", 2);
        String util = partes.length > 1 ? partes[1] : partes[0];
        for (String palavra : util.trim().toLowerCase().split("\\s+")) {
            if (!IGNORAR_UNIDADE.contains(palavra)) {
                return Normalizer.normalize(palavra, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                        .replaceAll("[^a-z0-9]", "");
            }
        }
        return "";
    }

    /**
     * Uma linha por CPF: se houver mais de uma, vale a que libera o acesso; senão, a primeira. Linhas sem CPF
     * ficam juntas sob a chave nula, como no legado.
     */
    public static Collection<CadastroEducacional> consolidarPorCpf(List<CadastroEducacional> cadastros) {
        Map<String, CadastroEducacional> porCpf = new LinkedHashMap<>();
        for (CadastroEducacional c : cadastros) {
            String chave = cpf(c.cpf());
            CadastroEducacional atual = porCpf.get(chave);
            if (atual == null || (!permitido(atual.codStatus()) && permitido(c.codStatus()))) {
                porCpf.put(chave, c);
            }
        }
        return porCpf.values();
    }
}
