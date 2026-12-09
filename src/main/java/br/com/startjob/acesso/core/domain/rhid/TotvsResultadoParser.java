package br.com.startjob.acesso.core.domain.rhid;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Lê o NewDataSet/Resultado devolvido pelo wsConsultaSQL do TOTVS RM (sentença API.PTO.001), como o
 * RhidTotvsResultadoParser do legado. O id externo é o CPF.
 */
public final class TotvsResultadoParser {

    private static final String[] TAGS_DATA_INICIO_UTILIZA = {
            "DATAINICIOUTILIZA", "DTINICIOUTILIZA", "DATAINICIOHISTORICO",
            "DATAINICIOUTILIZAPONTO", "DTINICIO", "DATAINICIO"
    };

    private TotvsResultadoParser() {
    }

    public static List<FuncionarioExterno> parse(String soapResponse) {
        List<FuncionarioExterno> lista = new ArrayList<>();
        if (soapResponse == null || soapResponse.isBlank()) {
            return lista;
        }
        int start = soapResponse.indexOf("&lt;NewDataSet&gt;");
        if (start < 0) {
            start = soapResponse.indexOf("<NewDataSet>");
        }
        int end = soapResponse.indexOf("&lt;/NewDataSet&gt;");
        int endLen = "&lt;/NewDataSet&gt;".length();
        if (end < 0) {
            end = soapResponse.indexOf("</NewDataSet>");
            endLen = "</NewDataSet>".length();
        }
        if (start < 0 || end < 0) {
            return lista;
        }
        String xml = soapResponse.substring(start, end + endLen)
                .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            NodeList resultados = doc.getElementsByTagName("Resultado");
            for (int i = 0; i < resultados.getLength(); i++) {
                FuncionarioExterno f = mapear((Element) resultados.item(i));
                if (f != null) {
                    lista.add(f);
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Resposta TOTVS inválida: " + e.getMessage(), e);
        }
        return lista;
    }

    private static FuncionarioExterno mapear(Element r) {
        String cpf = RhidRegras.normalizarCpf11(tag(r, "CPF"));
        if (cpf == null) {
            cpf = RhidRegras.normalizarCpf11(tag(r, "IDEXTERNO"));
        }
        if (cpf == null) {
            return null;
        }
        FuncionarioExterno f = new FuncionarioExterno();
        f.setIdExterno(cpf);
        f.setCpf(cpf);
        f.setNome(tag(r, "NOME"));
        f.setPis(RhidRegras.numeros(tag(r, "PIS")));
        f.setMatricula(tag(r, "MATRICULA"));
        f.setStatus(status(tag(r, "STATUS"), tag(r, "SITUACAOATUAL")));
        f.setDataAdmissao(data(tag(r, "DATAADMISSAO")));
        f.setDataAlteracao(data(tag(r, "DATAALTERACAO")));
        f.setCnpjEmpresa(tag(r, "CNPJEMPRESA"));
        f.setNomeHorario(tag(r, "NOMEHORARIO"));
        f.setNomeDepartamento(tag(r, "NOMEDEPARTAMENTO"));
        f.setNomeCargo(tag(r, "NOMECARGO"));
        LocalDateTime nascimento = data(tag(r, "DATANASCIMENTO"));
        f.setDataNascimento(nascimento == null ? null : nascimento.toLocalDate());
        f.setRg(tag(r, "RG"));
        f.setCtps(tag(r, "CTPS"));
        f.setNumFolha(tag(r, "NUMFOLHA"));
        String admin = tag(r, "ADMIN");
        f.setAdmin(admin != null && ("1".equals(admin) || "true".equalsIgnoreCase(admin)));
        f.setEndereco(tag(r, "ENDERECO"));
        f.setBairro(tag(r, "BAIRRO"));
        f.setCidade(tag(r, "CIDADE"));
        f.setUf(tag(r, "UF"));
        f.setCep(tag(r, "CEP"));
        f.setTelefone(tag(r, "TELEFONE"));
        aplicarUtilizaPonto(r, f);
        return f;
    }

    /** 1 ativo, 0 inativo; situação F, V ou Z fica ativa e D (demitido) inativa. */
    static int status(String status, String situacao) {
        if (situacao != null) {
            String s = situacao.trim();
            if ("F".equalsIgnoreCase(s) || "V".equalsIgnoreCase(s) || "Z".equalsIgnoreCase(s)) {
                return 1;
            }
            if ("D".equalsIgnoreCase(s)) {
                return 0;
            }
        }
        if (status != null && "D".equalsIgnoreCase(status.trim())) {
            return 0;
        }
        try {
            return status == null || status.isBlank() ? 1 : Integer.parseInt(status.trim());
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /** UTILIZAHISTORICO vigente (maior data de início); sem ele, USAPONTO. Ausente, vazio ou -1 é não. */
    private static void aplicarUtilizaPonto(Element r, FuncionarioExterno f) {
        List<String> utiliza = filhosComPrefixo(r, "UTILIZAHISTORICO");
        List<String> datas = primeirasTags(r);
        if (utiliza.isEmpty()) {
            String usa = tag(r, "USAPONTO");
            f.setUtilizaPonto(flag(usa));
            f.setDataInicioUtilizaPonto(ultimaData(datas));
            return;
        }
        int escolhido = utiliza.size() - 1;
        LocalDateTime melhor = null;
        for (int i = 0; i < Math.min(utiliza.size(), datas.size()); i++) {
            LocalDateTime d = data(datas.get(i));
            if (d != null && (melhor == null || d.isAfter(melhor))) {
                melhor = d;
                escolhido = i;
            }
        }
        f.setUtilizaPonto(flag(utiliza.get(escolhido)));
        f.setDataInicioUtilizaPonto(melhor != null ? melhor : ultimaData(datas));
    }

    private static Boolean flag(String v) {
        if (v == null || v.isBlank() || "-1".equals(v.trim())) {
            return Boolean.FALSE;
        }
        String t = v.trim();
        return "1".equals(t) || "S".equalsIgnoreCase(t) || "true".equalsIgnoreCase(t) || "sim".equalsIgnoreCase(t);
    }

    static LocalDateTime data(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        String t = v.trim();
        try {
            return LocalDateTime.parse(t.length() > 19 ? t.substring(0, 19) : t);
        } catch (DateTimeParseException ignored) {
            // sem hora
        }
        try {
            return LocalDate.parse(t.length() > 10 ? t.substring(0, 10) : t).atStartOfDay();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String tag(Element e, String nome) {
        NodeList l = e.getElementsByTagName(nome);
        if (l.getLength() == 0) {
            return null;
        }
        String t = l.item(0).getTextContent();
        return t != null ? t.trim() : null;
    }

    private static List<String> filhosComPrefixo(Element e, String prefixo) {
        List<String> r = new ArrayList<>();
        NodeList filhos = e.getChildNodes();
        for (int i = 0; i < filhos.getLength(); i++) {
            Node n = filhos.item(i);
            if (n instanceof Element el && el.getTagName().toUpperCase().startsWith(prefixo)) {
                String t = el.getTextContent();
                if (t != null && !t.isBlank()) {
                    r.add(t.trim());
                }
            }
        }
        return r;
    }

    private static List<String> primeirasTags(Element e) {
        for (String nome : TAGS_DATA_INICIO_UTILIZA) {
            List<String> r = new ArrayList<>();
            NodeList l = e.getElementsByTagName(nome);
            for (int i = 0; i < l.getLength(); i++) {
                String t = l.item(i).getTextContent();
                if (t != null && !t.isBlank()) {
                    r.add(t.trim());
                }
            }
            if (!r.isEmpty()) {
                return r;
            }
        }
        return new ArrayList<>();
    }

    private static LocalDateTime ultimaData(List<String> datas) {
        for (int i = datas.size() - 1; i >= 0; i--) {
            LocalDateTime d = data(datas.get(i));
            if (d != null) {
                return d;
            }
        }
        return null;
    }
}
