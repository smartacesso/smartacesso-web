package br.com.startjob.acesso.core.domain.rhid;

import br.com.startjob.acesso.core.gateway.RhidApiGateway;

import java.util.HashMap;
import java.util.Map;

/**
 * Pessoas já cadastradas no domínio RHID (CPF, PIS e matrícula → id), carregadas uma vez por domínio, como o
 * RhidPersonIndex do legado. Evita POST duplicado de quem não está no mapa local.
 */
public final class IndicePessoasRhid {

    private static final int PAGINA = 500;

    private final Map<String, Integer> porCpf = new HashMap<>();
    private final Map<String, Integer> porPis = new HashMap<>();
    private final Map<String, Integer> porMatricula = new HashMap<>();

    public static IndicePessoasRhid carregar(RhidApiGateway.Sessao rhid) {
        IndicePessoasRhid indice = new IndicePessoasRhid();
        int start = 0;
        int total = Integer.MAX_VALUE;
        while (start < total) {
            RhidApiGateway.Pagina p = rhid.listarPessoasIndice(start, PAGINA);
            p.data().forEach(indice::indexar);
            total = p.total() != null ? p.total() : start + p.data().size();
            if (p.data().isEmpty()) {
                break;
            }
            start += PAGINA;
        }
        return indice;
    }

    public int tamanho() {
        return porCpf.size();
    }

    public Integer buscar(FuncionarioExterno f) {
        String cpf = RhidRegras.normalizarCpf11(f.getCpf());
        if (cpf != null && porCpf.containsKey(cpf)) {
            return porCpf.get(cpf);
        }
        String pis = RhidRegras.numeros(f.getPis());
        if (pis != null && porPis.containsKey(pis)) {
            return porPis.get(pis);
        }
        if (cpf != null && porPis.containsKey("9" + cpf)) {
            return porPis.get("9" + cpf);
        }
        try {
            Integer id = porPis.get(String.valueOf(RhidRegras.resolverPisNumerico(f)));
            if (id != null) {
                return id;
            }
        } catch (RuntimeException ignored) {
            // sem PIS derivável
        }
        String matricula = RhidRegras.numeros(f.getMatricula());
        if (matricula != null && porMatricula.containsKey(matricula)) {
            return porMatricula.get(matricula);
        }
        if (cpf != null && porMatricula.containsKey(cpf)) {
            return porMatricula.get(cpf);
        }
        String externo = RhidRegras.numeros(f.getIdExterno());
        return externo == null ? null : porMatricula.get(externo);
    }

    public void registrar(FuncionarioExterno f, Integer idRhid) {
        if (idRhid == null) {
            return;
        }
        String cpf = RhidRegras.normalizarCpf11(f.getCpf());
        if (cpf != null) {
            porCpf.put(cpf, idRhid);
        }
        try {
            porPis.put(String.valueOf(RhidRegras.resolverPisNumerico(f)), idRhid);
        } catch (RuntimeException ignored) {
            // sem PIS derivável
        }
        String pis = RhidRegras.numeros(f.getPis());
        if (pis != null) {
            porPis.put(pis, idRhid);
        }
        matricula(f.getMatricula(), idRhid);
        matricula(f.getIdExterno(), idRhid);
        if (cpf != null) {
            matricula(cpf, idRhid);
        }
    }

    private void matricula(String valor, Integer id) {
        String m = RhidRegras.numeros(valor);
        if (m != null) {
            porMatricula.put(m, id);
        }
    }

    private void indexar(Map<String, Object> linha) {
        Integer id = CatalogoRhid.inteiro(linha.get("id"));
        if (id == null) {
            return;
        }
        Object cpfBruto = linha.get("cpf");
        String cpf = cpfBruto == null ? null : RhidRegras.normalizarCpf11(numeroComoTexto(cpfBruto));
        if (cpf != null) {
            porCpf.put(cpf, id);
            porPis.put("9" + cpf, id);
        }
        Object pisBruto = linha.get("pis");
        String pis = pisBruto == null ? null : RhidRegras.numeros(numeroComoTexto(pisBruto));
        if (pis != null) {
            porPis.put(pis, id);
            if (pis.length() == 12 && pis.charAt(0) == '9') {
                porCpf.put(pis.substring(1), id);
            }
        }
        Object reg = linha.get("registration");
        String m = reg == null ? null : RhidRegras.numeros(numeroComoTexto(reg));
        if (m != null) {
            porMatricula.put(m, id);
        }
    }

    private static String numeroComoTexto(Object v) {
        if (v instanceof Number n) {
            return String.valueOf(n.longValue());
        }
        return String.valueOf(v);
    }
}
