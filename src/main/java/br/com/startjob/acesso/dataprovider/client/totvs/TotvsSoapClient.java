package br.com.startjob.acesso.dataprovider.client.totvs;

import br.com.startjob.acesso.core.gateway.TotvsConsultaGateway;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/** RealizarConsultaSQL do wsConsultaSQL do TOTVS RM, como o RhidTotvsSoapClient do legado. */
@Component
public class TotvsSoapClient implements TotvsConsultaGateway {

    static final String SOAP_ACTION = "http://www.totvs.com/IwsConsultaSQL/RealizarConsultaSQL";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    @Override
    public String consultar(String url, String usuario, String senha, String codColigada, String codSentenca,
                            String codSistema, String parameters) {
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("Informe a URL do wsConsultaSQL TOTVS na configuração RHID.");
        }
        if (usuario == null || usuario.isBlank()) {
            throw new IllegalStateException("Informe o usuário TOTVS na configuração RHID.");
        }
        if (senha == null || senha.isBlank()) {
            throw new IllegalStateException("Informe a senha TOTVS na configuração RHID.");
        }
        String xml = envelope(padrao(codSentenca, "API.PTO.001"), padrao(codColigada, "1"), padrao(codSistema, "A"),
                parameters);
        String auth = Base64.getEncoder().encodeToString((usuario + ":" + senha).getBytes(StandardCharsets.UTF_8));
        HttpRequest req = HttpRequest.newBuilder(URI.create(url.trim())).timeout(Duration.ofMinutes(10))
                .header("Content-Type", "text/xml;charset=UTF-8")
                .header("Accept", "text/xml")
                .header("SOAPAction", SOAP_ACTION)
                .header("Authorization", "Basic " + auth)
                .POST(HttpRequest.BodyPublishers.ofString(xml, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() < 200 || r.statusCode() >= 300) {
                String corpo = r.body() == null ? "" : r.body();
                throw new IllegalStateException("Erro HTTP " + r.statusCode() + " na consulta TOTVS: "
                        + (corpo.length() <= 500 ? corpo : corpo.substring(0, 500) + "..."));
            }
            return r.body();
        } catch (IOException e) {
            throw new IllegalStateException("Falha de conexão com o TOTVS: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Consulta TOTVS interrompida", e);
        }
    }

    static String envelope(String codSentenca, String codColigada, String codSistema, String parameters) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" "
                + "xmlns:tot=\"http://www.totvs.com/\"><soapenv:Header/><soapenv:Body><tot:RealizarConsultaSQL>"
                + "<tot:codSentenca>" + xml(codSentenca) + "</tot:codSentenca>"
                + "<tot:codColigada>" + xml(codColigada) + "</tot:codColigada>"
                + "<tot:codSistema>" + xml(codSistema) + "</tot:codSistema>"
                + "<tot:parameters>" + xml(parameters) + "</tot:parameters>"
                + "</tot:RealizarConsultaSQL></soapenv:Body></soapenv:Envelope>";
    }

    private static String padrao(String v, String p) {
        return v != null && !v.isBlank() ? v.trim() : p;
    }

    private static String xml(String v) {
        if (v == null) {
            return "";
        }
        return v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
