package br.com.startjob.acesso.core.domain.salesiano;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Lê o NewDataSet da resposta do wsConsultaSQL (sentença RDC.API.002), como o parseCadastros do legado. */
public final class TotvsEducacionalParser {

    private TotvsEducacionalParser() {
    }

    public static List<CadastroEducacional> parse(String soap) {
        List<CadastroEducacional> lista = new ArrayList<>();
        if (soap == null || soap.isBlank()) {
            return lista;
        }
        int inicio = soap.indexOf("&lt;NewDataSet&gt;");
        int fim = soap.indexOf("&lt;/NewDataSet&gt;");
        int fimLen = "&lt;/NewDataSet&gt;".length();
        if (inicio < 0) {
            inicio = soap.indexOf("<NewDataSet>");
            fim = soap.indexOf("</NewDataSet>");
            fimLen = "</NewDataSet>".length();
        }
        if (inicio < 0 || fim < 0) {
            return lista;
        }
        String xml = soap.substring(inicio, fim + fimLen).replace("&lt;", "<").replace("&gt;", ">")
                .replace("&amp;", "&");
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(false);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            NodeList rs = doc.getElementsByTagName("Resultado");
            for (int i = 0; i < rs.getLength(); i++) {
                Element r = (Element) rs.item(i);
                lista.add(new CadastroEducacional(inteiro(tag(r, "CODCOLIGADA")), inteiro(tag(r, "CODFILIAL")),
                        tag(r, "ORIGEM"), tag(r, "NOMECOLIGADA"), tag(r, "CNPJFILIAL"), tag(r, "NOMEFILIAL"),
                        tag(r, "NOME"), tag(r, "GENERO"), tag(r, "MATRICULA"), tag(r, "CODTURMA"), tag(r, "CURSO"),
                        tag(r, "CPF"), tag(r, "CODSTATUS")));
            }
        } catch (Exception e) {
            throw new IllegalStateException("Resposta do TOTVS Educacional inválida: " + e.getMessage(), e);
        }
        return lista;
    }

    private static String tag(Element e, String nome) {
        NodeList l = e.getElementsByTagName(nome);
        return l.getLength() > 0 ? l.item(0).getTextContent().trim() : "";
    }

    private static int inteiro(String v) {
        try {
            return v == null || v.isBlank() ? 0 : Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
