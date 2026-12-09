package br.com.startjob.acesso.dataprovider.client.rhid;

import br.com.startjob.acesso.core.gateway.RhidApiGateway;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Uma sessão (domínio) na API do RHID, com as regras do RhidService do legado: token do login reaproveitado e
 * renovado em 401, até 12 tentativas em 429 e mensagens de erro do próprio RHID quando vierem.
 */
@Slf4j
class RhidSessaoHttp implements RhidApiGateway.Sessao {

    static final int MAX_TENTATIVAS = 12;
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final TypeReference<Map<String, Object>> MAPA = new TypeReference<>() {
    };

    private final HttpClient http;
    private final ObjectMapper json;
    private final String baseUrl;
    private final String email;
    private final String senha;
    private final String dominio;
    private final RitmoRhid ritmo;
    private String token;
    private String contexto;
    private int requisicoes;

    RhidSessaoHttp(HttpClient http, ObjectMapper json, String baseUrl, String email, String senha, String dominio,
                   RitmoRhid ritmo) {
        this.http = http;
        this.json = json;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.email = email;
        this.senha = senha;
        this.dominio = dominio;
        this.ritmo = ritmo;
    }

    @Override
    public void contexto(String contexto) {
        this.contexto = contexto;
    }

    @Override
    public RhidApiGateway.Login login() {
        if (email == null || senha == null) {
            throw new IllegalStateException("Credenciais do RHID não foram inicializadas.");
        }
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("email", email);
        corpo.put("password", senha);
        corpo.put("domain", dominio);
        HttpResponse<byte[]> r = enviar("POST", "/login.svc/", corpoJson(corpo), Map.of(), 1);
        String body = texto(r.body());
        if (r.statusCode() != 200 && r.statusCode() != 201
                && !(r.statusCode() == 400 && body != null && body.contains("listCustomer"))) {
            throw erroHttp(r.statusCode(), body);
        }
        JsonNode n = arvore(body, "login");
        String t = textoNo(n, "accessToken");
        if (t == null) {
            t = textoNo(n, "token");
        }
        if (t != null && !t.isEmpty()) {
            token = t;
        }
        JsonNode clientes = n.get("listCustomer");
        boolean varios = clientes != null && clientes.isArray() && !clientes.isEmpty();
        return new RhidApiGateway.Login(t, textoNo(n, "error"), varios);
    }

    @Override
    public RhidApiGateway.Pagina listar(String endpoint, int start, int length, String busca) {
        String q = "draw=1&start=" + start + "&length=" + length + "&" + p("search[value]", busca == null ? "" : busca)
                + "&" + p("search[regex]", "false") + "&" + p("order[0][column]", "1") + "&" + p("order[0][dir]", "asc")
                + colunas(new String[]{"id", "name"}, true);
        return pagina(textoOk(comToken("GET", endpoint + "?" + q, null, false, Map.of())));
    }

    @Override
    public RhidApiGateway.Pagina listarPessoasIndice(int start, int length) {
        String q = "draw=1&start=" + start + "&length=" + length + "&" + p("search[value]", "") + "&"
                + p("search[regex]", "false") + "&" + p("order[0][column]", "1") + "&" + p("order[0][dir]", "asc")
                + colunas(new String[]{"id", "name", "cpf", "pis", "registration"}, false);
        return pagina(textoOk(comToken("GET", "/customerdb/person.svc/a?" + q, null, false, Map.of())));
    }

    @Override
    public Map<String, Object> buscarPessoa(int idRhid) {
        JsonNode n = arvore(textoOk(comToken("GET", "/api.svc/person/" + idRhid, null, false, Map.of())), "pessoa");
        if (!n.isObject()) {
            throw new IllegalStateException("Resposta inesperada ao buscar pessoa id=" + idRhid + " no RHID.");
        }
        JsonNode alvo = n.has("person") && n.get("person").isObject() ? n.get("person")
                : n.has("data") && n.get("data").isObject() ? n.get("data") : n;
        return json.convertValue(alvo, MAPA);
    }

    @Override
    public Integer cadastrarPessoa(Map<String, Object> payload) {
        return novoId(textoOk(comToken("POST", "/customerdb/person.svc/a", corpoJson(payload), true, Map.of())));
    }

    @Override
    public void atualizarPessoa(Map<String, Object> payload) {
        textoOk(comToken("PUT", "/customerdb/person.svc/a", corpoJson(payload), true, Map.of()));
    }

    @Override
    public Integer cadastrarEmpresa(Map<String, Object> payload) {
        return novoId(textoOk(comToken("POST", "/customerdb/company.svc/a", corpoJson(payload), true, Map.of())));
    }

    @Override
    public void forcarRessincronizacao(int idEquipamento) {
        textoOk(comToken("GET", "/customerdb/person.svc/force_ressync_all?id=" + idEquipamento, null, false,
                Map.of()));
    }

    @Override
    public List<Integer> listarIdsEquipamentos() {
        List<Integer> ids = new ArrayList<>();
        int start = 0;
        int total = Integer.MAX_VALUE;
        while (start < total) {
            RhidApiGateway.Pagina p = listar("/customerdb/device.svc/a", start, 500, "");
            for (Map<String, Object> l : p.data()) {
                Object id = l.get("id");
                try {
                    if (id instanceof Number n) {
                        ids.add(n.intValue());
                    } else if (id instanceof String s && !s.isBlank()) {
                        ids.add(Integer.parseInt(s.trim()));
                    }
                } catch (NumberFormatException ignored) {
                    // linha inválida
                }
            }
            total = p.total() != null ? p.total() : start + p.data().size();
            if (p.data().isEmpty()) {
                break;
            }
            start += 500;
        }
        return ids;
    }

    @Override
    public byte[] baixarAfd(String codigoTipo, String dataIni, String dataFim, String jsonIdsEmpresas,
                            Integer idCompany, Integer idDepartment, Integer idCostCenter, Integer idPerson) {
        // O RHID exige os filtros na query; 0 = sem filtro.
        String endpoint = "/report.svc/exporta_arquivo/?tipo=" + codigoTipo + "&ini=" + dataIni + "&fim=" + dataFim
                + "&idCompany=" + zero(idCompany) + "&idDepartment=" + zero(idDepartment)
                + "&idCostCenter=" + zero(idCostCenter) + "&idPerson=" + zero(idPerson);
        HttpResponse<byte[]> r = comToken("POST", endpoint, jsonIdsEmpresas.getBytes(StandardCharsets.UTF_8), true,
                Map.of("Origin", "https://www.rhid.com.br", "Referer", "https://www.rhid.com.br/v2"));
        if (r.statusCode() == 200 || r.statusCode() == 201) {
            return r.body() == null ? new byte[0] : r.body();
        }
        throw erroHttp(r.statusCode(), texto(r.body()));
    }

    private HttpResponse<byte[]> comToken(String metodo, String caminho, byte[] corpo, boolean escrita,
                                          Map<String, String> extras) {
        garantirToken();
        HttpResponse<byte[]> r = null;
        for (int tentativa = 1; tentativa <= MAX_TENTATIVAS; tentativa++) {
            ritmo.aguardar(escrita);
            r = enviar(metodo, caminho, corpo, comAutorizacao(extras), tentativa);
            if (r.statusCode() == 401) {
                login();
                ritmo.aguardar(escrita);
                r = enviar(metodo, caminho, corpo, comAutorizacao(extras), tentativa);
            }
            if (r.statusCode() != 429 || tentativa == MAX_TENTATIVAS) {
                return r;
            }
            ritmo.registrar429(tentativa, metodo + " " + caminho, retryAfter(r));
        }
        return r;
    }

    private void garantirToken() {
        if (token != null) {
            return;
        }
        RhidApiGateway.Login l = login();
        if (l.requerSelecaoDominio()) {
            throw new IllegalStateException("Credenciais com múltiplos domínios. Informe o domínio na configuração.");
        }
        if (token == null) {
            throw new IllegalStateException("Não foi possível obter token de acesso no RHID.");
        }
    }

    private Map<String, String> comAutorizacao(Map<String, String> extras) {
        Map<String, String> h = new LinkedHashMap<>(extras);
        h.put("Authorization", "Bearer " + token);
        return h;
    }

    private HttpResponse<byte[]> enviar(String metodo, String caminho, byte[] corpo, Map<String, String> headers,
                                        int tentativa) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + caminho)).timeout(TIMEOUT)
                .header("Accept", "application/json");
        headers.forEach(b::header);
        HttpRequest.BodyPublisher pub = corpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(corpo);
        if (corpo != null) {
            b.header("Content-Type", "application/json");
        }
        b.method(metodo, pub);
        long inicio = System.currentTimeMillis();
        String ctx = contexto != null && !contexto.isBlank() ? ", ctx=" + contexto : "";
        String operacao = caminho.length() > 120 ? caminho.substring(0, 120) + "..." : caminho;
        try {
            HttpResponse<byte[]> r = http.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
            requisicoes++;
            log.info("RHID REQ #{} domínio={} {} {} → {} ({} ms{}, tentativa {})", requisicoes, dominio, metodo,
                    operacao, r.statusCode(), System.currentTimeMillis() - inicio, ctx, tentativa);
            return r;
        } catch (IOException e) {
            log.warn("RHID REQ domínio={} {} {} → falha de conexão ({} ms{})", dominio, metodo, operacao,
                    System.currentTimeMillis() - inicio, ctx);
            throw new IllegalStateException("Falha de conexão com RHID", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Chamada ao RHID interrompida", e);
        }
    }

    private String textoOk(HttpResponse<byte[]> r) {
        String body = texto(r.body());
        if (r.statusCode() == 200 || r.statusCode() == 201) {
            return body;
        }
        throw erroHttp(r.statusCode(), body);
    }

    private RhidApiGateway.Pagina pagina(String body) {
        JsonNode n = arvore(body, "listagem");
        List<Map<String, Object>> linhas = new ArrayList<>();
        JsonNode data = n.get("data");
        if (data != null && data.isArray()) {
            for (JsonNode l : data) {
                if (l.isObject()) {
                    linhas.add(json.convertValue(l, MAPA));
                }
            }
        }
        Integer total = n.hasNonNull("recordsFiltered") ? Integer.valueOf(n.get("recordsFiltered").asInt())
                : n.hasNonNull("recordsTotal") ? Integer.valueOf(n.get("recordsTotal").asInt()) : null;
        return new RhidApiGateway.Pagina(linhas, total);
    }

    private Integer novoId(String body) {
        JsonNode n = arvore(body, "cadastro");
        return n.hasNonNull("newID") ? n.get("newID").asInt() : null;
    }

    private JsonNode arvore(String body, String oque) {
        try {
            return json.readTree(body == null || body.isBlank() ? "{}" : body);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Erro ao processar resposta do RHID (" + oque + "): " + e.getMessage(), e);
        }
    }

    private byte[] corpoJson(Object corpo) {
        return json.writeValueAsBytes(corpo);
    }

    /** Mensagem "error" do RHID quando vier; senão uma por status, como o criarExcecaoHttp do legado. */
    IllegalStateException erroHttp(int status, String body) {
        String doRhid = null;
        try {
            if (body != null && !body.isBlank()) {
                JsonNode n = json.readTree(body);
                doRhid = textoNo(n, "error");
            }
        } catch (RuntimeException ignored) {
            // corpo não é JSON
        }
        if (doRhid != null) {
            return new IllegalStateException(doRhid);
        }
        String detalhe = resumir(body);
        return new IllegalStateException(switch (status) {
            case 400 -> "Dados inválidos enviados ao RHID: " + detalhe;
            case 401 -> "Não autorizado no RHID.";
            case 403 -> "Acesso negado ao RHID.";
            case 404 -> "Endpoint não encontrado no RHID.";
            case 429 -> "Erro 429 no RHID: " + detalhe;
            case 500 -> "Erro no RHID: " + detalhe;
            default -> "Erro " + status + " no RHID: " + detalhe;
        });
    }

    private static String resumir(String body) {
        if (body == null || body.isBlank()) {
            return "sem detalhes";
        }
        String l = body.trim();
        if (l.charAt(0) == '﻿') {
            l = l.substring(1).trim();
        }
        if (l.startsWith("<")) {
            return "resposta HTML do RHID — verifique IDs de empresas no body (ex.: [1]), período ini/fim e filtros "
                    + "opcionais (idCompany, idDepartment, etc.)";
        }
        return l.length() > 500 ? l.substring(0, 500) + "..." : l;
    }

    private static String colunas(String[] nomes, boolean todasOrdenaveis) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < nomes.length; i++) {
            sb.append('&').append(p("columns[" + i + "][data]", nomes[i]))
                    .append('&').append(p("columns[" + i + "][searchable]", "true"))
                    .append('&').append(p("columns[" + i + "][orderable]",
                            String.valueOf(todasOrdenaveis || i == 1)));
        }
        return sb.toString();
    }

    private static String p(String chave, String valor) {
        return URLEncoder.encode(chave, StandardCharsets.UTF_8) + "=" + URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }

    private static long retryAfter(HttpResponse<?> r) {
        return r.headers().firstValue("Retry-After").map(v -> {
            try {
                return Long.parseLong(v.trim()) * 1_000L;
            } catch (NumberFormatException e) {
                return 0L;
            }
        }).orElse(0L);
    }

    private static String textoNo(JsonNode n, String campo) {
        JsonNode v = n == null ? null : n.get(campo);
        return v == null || v.isNull() ? null : v.asString();
    }

    private static String texto(byte[] b) {
        return b == null ? null : new String(b, StandardCharsets.UTF_8);
    }

    private static int zero(Integer v) {
        return v == null ? 0 : v;
    }
}
