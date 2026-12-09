package br.com.startjob.acesso.core.domain.rhid;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TimeZone;

/**
 * Corpo das chamadas customerdb do RHID, como RhidPersonPayloadBuilder, RhidEmpresaPayloadBuilder e
 * RhidCredenciaisPreservadas do legado. Mapas com chave em ordem; valor nulo vira null no JSON.
 */
public final class RhidPayloads {

    /** Cartão e credenciais cadastrados à mão no RHID: o PUT os devolve para o sync não zerar. */
    static final String[] CREDENCIAIS = {"barcode", "cardCode", "rfid", "codigo", "password", "pin",
            "rfidString", "rfidStringCsv"};
    private static final DateTimeFormatter SHIFT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    private RhidPayloads() {
    }

    public static Map<String, Object> criarPessoa(FuncionarioExterno f) {
        LocalDateTime ref = f.getDataAdmissao() != null ? f.getDataAdmissao() : LocalDateTime.now();
        Map<String, Object> m = base(f, true);
        m.put("dateShiftsStartStr", ref.format(SHIFT));
        m.put("newIdShift", f.getIdShift());
        m.put("admissionDate", dataDotNet(ref));
        m.put("admissionDateStr", null);
        return m;
    }

    public static Map<String, Object> atualizarPessoa(FuncionarioExterno f, int idRhid, Map<String, Object> existente) {
        LocalDateTime ref = f.getDataAdmissao() != null ? f.getDataAdmissao() : LocalDateTime.now();
        Map<String, Object> m = base(f, false);
        m.put("id", idRhid);
        m.put("dateShiftsStartStr", null);
        m.put("newIdShift", null);
        m.put("admissionDate", dataDotNet(ref));
        m.put("admissionDateStr", null);
        if (existente != null) {
            for (String campo : CREDENCIAIS) {
                Object v = existente.get(campo);
                if (v instanceof Number || v instanceof String || v instanceof Boolean) {
                    m.put(campo, v);
                }
            }
        }
        return m;
    }

    public static Map<String, Object> criarEmpresa(String cnpj, int timeZone) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", cnpj);
        m.put("tradingName", cnpj);
        m.put("cnpj", cnpj);
        m.put("timeZone", timeZone);
        return m;
    }

    private static Map<String, Object> base(FuncionarioExterno f, boolean criacao) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("excluded", false);
        m.put("admin", Boolean.TRUE.equals(f.getAdmin()));
        m.put("applyAllGeofences", true);
        m.put("status", f.getStatus() != null ? f.getStatus() : 1);
        m.put("name", f.getNome());
        m.put("idCompany", f.getIdCompany());
        m.put("idDepartment", f.getIdDepartment());
        m.put("idCostCenter", f.getIdCostCenter());
        m.put("pis", RhidRegras.resolverPisNumerico(f));
        String cpf = RhidRegras.normalizarCpf11(f.getCpf());
        m.put("cpf", cpf == null ? null : Long.parseLong(cpf));
        m.put("registration", f.getMatricula() != null ? f.getMatricula() : "");
        m.put("email", texto(f.getEmail()));
        m.put("numFolha", texto(f.getNumFolha()));
        m.put("ctps", texto(f.getCtps()));
        m.put("rg", texto(f.getRg()));
        m.put("city", texto(f.getCidade()));
        m.put("address", texto(f.getEndereco()));
        m.put("district", texto(f.getBairro()));
        m.put("state", texto(f.getUf()));
        m.put("zip", texto(f.getCep()));
        m.put("phone", texto(f.getTelefone()));
        m.put("idPersonRole", f.getIdPersonRole());
        m.put("idPersonBoss", texto(f.getIdPersonBoss()));
        m.put("dateOfBirth", f.getDataNascimento() == null ? null : dataDotNet(f.getDataNascimento().atStartOfDay()));
        m.put("area", 0);
        m.put("saldoBancoHoras", 0);
        m.put("viaCracha", 1);
        m.put("idShiftAtual", 0);
        m.put("fotoPontoObrigatoriaWeb", true);
        m.put("genericShiftStartDateSelector", false);
        m.put("menuHistorico", true);
        m.put("menuInformacoesGerais", false);
        m.put("menuPontoDiario", false);
        m.put("menuQuiosque", true);
        m.put("menuSolicitacoes", true);
        m.put("permitirAlteracaoWeb", false);
        m.put("permitirMarcacaoWeb", false);
        m.put("useGeofencing", false);
        if (criacao) {
            // Só no POST: no PUT, sem estes campos, o RHID mantém cartão, RFID, código e PIN.
            m.put("barcode", "");
            m.put("cardCode", 0);
            m.put("rfid", 0);
            m.put("codigo", 0);
            m.put("password", 0);
            m.put("pin", 0);
            m.put("statusStr", f.getStatus() != null && f.getStatus() == 0 ? "Inativo" : "Ativo");
        }
        return m;
    }

    public static boolean temCredencial(Map<String, Object> pessoa) {
        if (pessoa == null) {
            return false;
        }
        for (String campo : CREDENCIAIS) {
            Object v = pessoa.get(campo);
            if (v instanceof String s && !s.isBlank()) {
                return true;
            }
            if (v instanceof Number n && n.longValue() != 0L) {
                return true;
            }
            if (v instanceof Boolean) {
                return true;
            }
        }
        return false;
    }

    /** "/Date(ms-0300)/" do .NET, no fuso de São Paulo, como o legado. */
    static String dataDotNet(LocalDateTime d) {
        long ms = d.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        int offsetMs = TimeZone.getTimeZone(SAO_PAULO).getOffset(ms);
        int horas = offsetMs / 3_600_000;
        int minutos = Math.abs((offsetMs / 60_000) % 60);
        return "/Date(" + ms + String.format("%s%02d%02d", horas >= 0 ? "+" : "-", Math.abs(horas), minutos) + ")/";
    }

    private static String texto(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
