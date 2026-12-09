package br.com.startjob.acesso.core.domain.rhid;

import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Junta os vínculos TOTVS do mesmo CPF (readmissões) num registro só, como o RhidFuncionarioConsolidadorCpf do
 * legado: vale o cadastro mais recente (admissão, depois alteração, depois matrícula), com o "utiliza ponto" do
 * histórico vigente desse cadastro e a maior data de alteração do grupo.
 */
@Slf4j
public final class ConsolidadorCpf {

    private ConsolidadorCpf() {
    }

    public static List<FuncionarioExterno> consolidar(List<FuncionarioExterno> funcionarios) {
        if (funcionarios == null || funcionarios.isEmpty()) {
            return funcionarios;
        }
        Map<String, List<FuncionarioExterno>> porCpf = new LinkedHashMap<>();
        List<FuncionarioExterno> r = new ArrayList<>();
        for (FuncionarioExterno f : funcionarios) {
            String cpf = RhidRegras.normalizarCpf11(f.getCpf());
            if (cpf == null) {
                cpf = RhidRegras.normalizarCpf11(f.getIdExterno());
            }
            if (cpf == null) {
                r.add(f);
            } else {
                porCpf.computeIfAbsent(cpf, k -> new ArrayList<>()).add(f);
            }
        }
        int grupos = 0;
        for (List<FuncionarioExterno> grupo : porCpf.values()) {
            if (grupo.size() > 1) {
                grupos++;
            }
            r.add(grupo.size() == 1 ? grupo.getFirst() : representante(grupo));
        }
        if (grupos > 0) {
            log.info("Consolidação por CPF: {} CPF(s) com vários vínculos, {} → {}", grupos, funcionarios.size(),
                    r.size());
        }
        return r;
    }

    static FuncionarioExterno representante(List<FuncionarioExterno> grupo) {
        FuncionarioExterno escolhido = null;
        LocalDateTime maxAlteracao = null;
        for (FuncionarioExterno c : grupo) {
            if (c.getDataAlteracao() != null && (maxAlteracao == null || c.getDataAlteracao().isAfter(maxAlteracao))) {
                maxAlteracao = c.getDataAlteracao();
            }
            if (escolhido == null || preferir(c, escolhido)) {
                escolhido = c;
            }
        }
        if (maxAlteracao != null) {
            escolhido.setDataAlteracao(maxAlteracao);
        }
        FuncionarioExterno vigente = escolhido;
        for (FuncionarioExterno c : grupo) {
            if (mesmoCadastro(c, escolhido) && comparar(c.getDataInicioUtilizaPonto(),
                    vigente.getDataInicioUtilizaPonto()) >= 0) {
                vigente = c;
            }
        }
        escolhido.setUtilizaPonto(vigente.getUtilizaPonto());
        escolhido.setDataInicioUtilizaPonto(vigente.getDataInicioUtilizaPonto());
        return escolhido;
    }

    private static boolean preferir(FuncionarioExterno c, FuncionarioExterno atual) {
        int a = comparar(c.getDataAdmissao(), atual.getDataAdmissao());
        if (a != 0) {
            return a > 0;
        }
        int b = comparar(c.getDataAlteracao(), atual.getDataAlteracao());
        if (b != 0) {
            return b > 0;
        }
        int m = compararMatricula(c.getMatricula(), atual.getMatricula());
        return m == 0 || m > 0;
    }

    private static boolean mesmoCadastro(FuncionarioExterno a, FuncionarioExterno b) {
        String ma = matricula(a.getMatricula());
        String mb = matricula(b.getMatricula());
        if (ma != null || mb != null) {
            return ma != null && ma.equals(mb);
        }
        return true;
    }

    private static int comparar(LocalDateTime a, LocalDateTime b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return -1;
        }
        return b == null ? 1 : a.compareTo(b);
    }

    private static int compararMatricula(String a, String b) {
        String na = matricula(a);
        String nb = matricula(b);
        if (na == null && nb == null) {
            return 0;
        }
        if (na == null) {
            return -1;
        }
        if (nb == null) {
            return 1;
        }
        try {
            return Long.compare(Long.parseLong(na), Long.parseLong(nb));
        } catch (NumberFormatException e) {
            return na.compareTo(nb);
        }
    }

    private static String matricula(String m) {
        if (m == null || m.isBlank()) {
            return null;
        }
        String n = m.replaceAll("\\D", "");
        if (n.isEmpty()) {
            return m.trim();
        }
        String s = n.replaceFirst("^0+", "");
        return s.isEmpty() ? "0" : s;
    }
}
