package br.com.startjob.acesso.core.domain.rhid;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Regras puras da integração RHID do legado: CPF/PIS (RhidPisUtil), CNPJ (CnpjUtils), horários das rotinas e
 * do AFD (RhidAfdExportacaoService) e a leitura das mensagens de erro do RHID (RhidPersonLookup).
 */
public final class RhidRegras {

    private RhidRegras() {
    }

    // ---- CPF e PIS ----

    public static String normalizarCpf11(String cpf) {
        String n = numeros(cpf);
        if (n == null) {
            return null;
        }
        if (n.length() < 11) {
            n = String.format("%011d", Long.parseLong(n));
        } else if (n.length() > 11) {
            n = n.substring(0, 11);
        }
        return n.length() == 11 ? n : null;
    }

    /** PIS informado ou, sem ele, 9 + CPF (12 dígitos). */
    public static long resolverPisNumerico(FuncionarioExterno f) {
        String pis = numeros(f.getPis());
        if (pis != null) {
            return Long.parseLong(pis);
        }
        String cpf = normalizarCpf11(f.getCpf());
        if (cpf == null) {
            throw new IllegalArgumentException("CPF obrigatório quando PIS não informado.");
        }
        return Long.parseLong("9" + cpf);
    }

    public static boolean possuiPisOuCpf(FuncionarioExterno f) {
        return numeros(f.getPis()) != null || normalizarCpf11(f.getCpf()) != null;
    }

    public static String numeros(String v) {
        if (v == null) {
            return null;
        }
        String n = v.replaceAll("\\D", "");
        return n.isEmpty() ? null : n;
    }

    // ---- CNPJ ----

    /** CPF no campo CNPJ (ex.: CNPJEMPRESA do TOTVS com o CPF). */
    public static boolean isCpfInformadoComoCnpj(String valor) {
        String n = numeros(valor);
        if (n == null) {
            return false;
        }
        if (n.length() == 11) {
            return true;
        }
        if (n.length() == 14 && n.startsWith("000")) {
            return true;
        }
        return n.length() > 14 && n.substring(n.length() - 14).startsWith("000");
    }

    public static String normalizarCnpj14(String valor) {
        if (isCpfInformadoComoCnpj(valor)) {
            return null;
        }
        String n = numeros(valor);
        if (n == null) {
            return null;
        }
        if (n.length() > 14) {
            n = n.substring(n.length() - 14);
        }
        return "0".repeat(14 - n.length()) + n;
    }

    public static boolean validaCnpj(String cnpj) {
        String n = numeros(cnpj);
        if (n == null || n.length() != 14) {
            return false;
        }
        int[] p1 = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int[] p2 = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        return digito(n, p1) == n.charAt(12) - '0' && digito(n, p2) == n.charAt(13) - '0';
    }

    private static int digito(String n, int[] pesos) {
        int soma = 0;
        for (int i = 0; i < pesos.length; i++) {
            soma += (n.charAt(i) - '0') * pesos[i];
        }
        int d = 11 - soma % 11;
        return d >= 10 ? 0 : d;
    }

    // ---- Horários ----

    /** "8, 12;22" → [8, 12, 22] (0 a 23, sem repetir, em ordem). */
    public static List<Integer> parseHoras(String texto) {
        List<Integer> horas = new ArrayList<>();
        if (texto == null || texto.isBlank()) {
            return horas;
        }
        for (String parte : texto.split("[,;\\s]+")) {
            try {
                int h = Integer.parseInt(parte.trim());
                if (h >= 0 && h <= 23 && !horas.contains(h)) {
                    horas.add(h);
                }
            } catch (NumberFormatException ignored) {
                // token inválido
            }
        }
        horas.sort(Integer::compareTo);
        return horas;
    }

    /** Horas em texto, ou a hora única antiga, ou o padrão. */
    public static List<Integer> resolverHoras(String texto, Integer horaLegada, int padrao) {
        List<Integer> horas = parseHoras(texto);
        if (!horas.isEmpty()) {
            return horas;
        }
        if (horaLegada != null && horaLegada >= 0 && horaLegada <= 23) {
            return new ArrayList<>(List.of(horaLegada));
        }
        return new ArrayList<>(List.of(padrao));
    }

    /** Corpo do AFD: aceita [1], 1, 1,2 ou 1;2 e devolve um array JSON de inteiros. */
    public static String normalizarJsonIdsEmpresas(String ids) {
        if (ids == null) {
            throw new IllegalArgumentException("IDs de empresas AFD não informados.");
        }
        String limpo = ids.trim();
        if (!limpo.isEmpty() && limpo.charAt(0) == '﻿') {
            limpo = limpo.substring(1).trim();
        }
        if (limpo.startsWith("[") && limpo.endsWith("]")) {
            limpo = limpo.substring(1, limpo.length() - 1).trim();
            if (limpo.isEmpty()) {
                throw new IllegalArgumentException("Informe ao menos um ID de empresa no array AFD.");
            }
        }
        if (limpo.isEmpty()) {
            throw new IllegalArgumentException("IDs de empresas AFD não informados.");
        }
        List<String> lista = new ArrayList<>();
        for (String parte : limpo.split("[,;\\s]+")) {
            if (parte.isBlank()) {
                continue;
            }
            try {
                lista.add(String.valueOf(Integer.parseInt(parte.trim())));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("IDs de empresas AFD inválidos: \"" + ids.trim()
                        + "\". Use [1], 1 ou 1,2.");
            }
        }
        if (lista.isEmpty()) {
            throw new IllegalArgumentException("IDs de empresas AFD não informados.");
        }
        return "[" + String.join(",", lista) + "]";
    }

    // ---- Mensagens do RHID ----

    public static boolean indicaFuncionarioJaExiste(String mensagem) {
        if (mensagem == null) {
            return false;
        }
        String m = mensagem.toLowerCase(Locale.ROOT);
        return m.contains("já existe") || m.contains("ja existe") || m.contains("existe outro")
                || m.contains("already exist") || m.contains("duplic") || m.contains("cadastrado")
                || m.contains("esse pis") || m.contains("esse cpf") || m.contains("pis já") || m.contains("pis ja")
                || m.contains("cpf já") || m.contains("cpf ja");
    }

    /** Duplicidade ou limite de licença num cadastro: não impede avançar a última exportação. */
    public static boolean indicaErroNaoBloqueante(String mensagem) {
        if (mensagem == null || mensagem.isBlank()) {
            return false;
        }
        return mensagem.toLowerCase(Locale.ROOT).contains("limite de funcion") || indicaFuncionarioJaExiste(mensagem);
    }

    public static String chaveMapa(String dominio, String idExterno) {
        return dominio.trim().toLowerCase(Locale.ROOT) + "::" + idExterno.trim();
    }
}
