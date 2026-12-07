package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.pedestre.CadastroDaEstacao;
import br.com.startjob.acesso.core.usecase.pedestre.ReceberCadastrosDaEstacaoUseCase;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Cadastros que a estação sobe (DesktopApiService.uploadVisitantes do legado), no JSON do
 * UploadVisitantesData do Core: quase tudo em texto, datas em "dd/MM/yyyy HH:mm:ss:sss" no relógio da
 * estação, booleanos como "true"/"false" e listas de regras, documentos, mensagens, equipamentos, acessos e
 * biometrias.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/access")
@Tag(name = "API da estação: cadastros", description = "Pedestres e visitantes criados ou editados na portaria")
public class CadastroEstacaoController {

    /** O "sss" repete os segundos: é o formato que o Core manda, lido como o legado lia. */
    static final String FORMATO_DATA = "dd/MM/yyyy HH:mm:ss:sss";

    private final ReceberCadastrosDaEstacaoUseCase useCase;
    private final ObjectMapper objectMapper;

    @Operation(summary = "Recebe cadastros criados ou editados na portaria",
            description = "Responde quantos foram processados, ignorados (sem nome) e com erro. Um cadastro de "
                    + "outro cliente ou de outra pessoa com o mesmo id é recusado sem gravar nada.")
    @PostMapping(value = "/uploadVisitantes", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Object> uploadVisitantes(@RequestBody(required = false) String corpo,
                                                   @AuthenticationPrincipal StationPrincipal estacao) {
        if (corpo == null || corpo.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Corpo da requisição vazio"));
        }
        JsonNode lista;
        try {
            lista = objectMapper.readTree(corpo);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("erro", "JSON inválido ou malformado"));
        }
        if (lista == null || !lista.isArray()) {
            return ResponseEntity.badRequest().body(Map.of("erro", "JSON inválido ou malformado"));
        }
        if (lista.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Lista vazia"));
        }
        List<CadastroDaEstacao> cadastros = new ArrayList<>();
        int invalidos = 0;
        for (JsonNode item : lista) {
            try {
                cadastros.add(paraCadastro(item));
            } catch (RuntimeException e) {
                log.warn("uploadVisitantes: item ilegível ignorado", e);
                invalidos++;
            }
        }
        ReceberCadastrosDaEstacaoUseCase.Resumo r = useCase.receber(estacao.clienteId(), estacao.usuarioOuEstacaoId(),
                cadastros);
        return ResponseEntity.ok(Map.of("status", "finalizado", "processados", r.processados(),
                "ignorados", r.ignorados(), "erros", r.erros() + invalidos, "tempoTotalMs", r.tempoTotalMs()));
    }

    static CadastroDaEstacao paraCadastro(JsonNode j) {
        String idTemp = texto(j, "idTemp");
        if (vazio(idTemp)) {
            idTemp = texto(j, "idDesktop");
        }
        return new CadastroDaEstacao(
                numero(texto(j, "id")), numero(texto(j, "idCliente")), numero(idTemp), texto(j, "uniqueId"),
                aparado(texto(j, "nome")), data(texto(j, "dataNascimento")),
                texto(j, "email"), texto(j, "cpf"), texto(j, "genero"), texto(j, "rg"), texto(j, "telefone"),
                texto(j, "celular"), texto(j, "observacoes"),
                numero(texto(j, "idLocal")), texto(j, "uuidLocal"), texto(j, "tipo"),
                numero(texto(j, "idEmpresaVisitada")), texto(j, "empresaVisitada"), numero(texto(j, "idEmpresa")),
                numero(texto(j, "idDepartamento")), numero(texto(j, "idCentroCusto")), numero(texto(j, "idCargo")),
                numero(texto(j, "idUsuario")),
                base64(texto(j, "foto")),
                texto(j, "status"), texto(j, "matricula"), texto(j, "numeroCartao"),
                Boolean.parseBoolean(texto(j, "sempreLiberado")), Boolean.parseBoolean(texto(j, "acessoLivre")),
                Boolean.parseBoolean(texto(j, "habilitarTeclado")),
                Boolean.parseBoolean(texto(j, "enviaSmsAoPassarNaCatraca")),
                texto(j, "justificativa"),
                texto(j, "agendamentoLiberado") == null ? null : Boolean.valueOf(texto(j, "agendamentoLiberado")),
                texto(j, "luxandIdentifier"),
                inteiro(texto(j, "qtdeAcessosAntesSinc")),
                new CadastroDaEstacao.Endereco(texto(j, "cep"), texto(j, "logradouro"), texto(j, "numero"),
                        texto(j, "complemento"), texto(j, "bairro"), texto(j, "cidade"), texto(j, "estado")),
                texto(j, "tipoQRCode"), texto(j, "qrCodeParaAcesso"),
                data(texto(j, "dataCadastroFotoNaHikivision")),
                data(texto(j, "dataInicioPeriodoAgendamento")), data(texto(j, "dataFimPeriodoAgendamento")),
                data(texto(j, "sincronizadoAteWeb")),
                numero(texto(j, "idRegra")), numero(texto(j, "qtdeCreditos")),
                Boolean.parseBoolean(texto(j, "reporAcessoVisitante")),
                lista(j, "pedestresRegras", r -> new CadastroDaEstacao.Regra(
                        Boolean.parseBoolean(texto(r, "removido")), numero(texto(r, "idPedestreRegra")),
                        numero(texto(r, "idRegraPR")), data(texto(r, "validadeRegraPR")),
                        numero(texto(r, "qtdeDeCreditosPR")), numero(texto(r, "qtdeTotalDeCreditosPR")),
                        numero(texto(r, "diasValidadeCreditoPR")), data(texto(r, "dataInicioPeriodoPR")),
                        data(texto(r, "dataFimPeriodo")), aparado(texto(r, "loteConsumoPR")),
                        numero(texto(r, "consumosCreditoPR")))),
                lista(j, "documentos", d -> new CadastroDaEstacao.Documento(
                        Boolean.parseBoolean(texto(d, "removido")), numero(texto(d, "idDocumento")),
                        texto(d, "nomeDoc"), data(texto(d, "validadeDoc")), base64(texto(d, "arquivoDoc")))),
                lista(j, "mensagens", m -> new CadastroDaEstacao.Mensagem(
                        Boolean.parseBoolean(texto(m, "removido")), numero(texto(m, "idMensagem")),
                        texto(m, "nomeMsg"), texto(m, "statusMsg"), texto(m, "mensagemMsg"),
                        numero(texto(m, "quantidadeMsg")), data(texto(m, "validadeMsg")))),
                responsaveis(j),
                j.has("equipamentos") && j.get("equipamentos").isArray()
                        ? lista(j, "equipamentos", e -> new CadastroDaEstacao.Equipamento(
                        Boolean.parseBoolean(texto(e, "removido")), texto(e, "idEquipamento"),
                        texto(e, "nomeEquipamento"), data(texto(e, "validadeEquipamento"))))
                        : null,
                lista(j, "acessos", a -> new CadastroDaEstacao.Acesso(dataAcesso(texto(a, "dataAcesso")),
                        texto(a, "statusAcesso"), texto(a, "localizacao"), texto(a, "razao"), texto(a, "direcao"),
                        texto(a, "equipamento"))),
                lista(j, "biometrias", b -> new CadastroDaEstacao.Biometria(texto(b, "finger"),
                        base64(texto(b, "template")), base64(texto(b, "sample")))));
    }

    /** responsavelIds e responsavelUniqueIds, na mesma ordem. Sem responsavelIds, null: não mexe nos vínculos. */
    private static List<CadastroDaEstacao.Responsavel> responsaveis(JsonNode j) {
        JsonNode ids = j.get("responsavelIds");
        if (ids == null || !ids.isArray()) {
            return null;
        }
        JsonNode uniqueIds = j.get("responsavelUniqueIds");
        List<CadastroDaEstacao.Responsavel> r = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            JsonNode id = ids.get(i);
            String u = uniqueIds != null && uniqueIds.isArray() && i < uniqueIds.size() && !uniqueIds.get(i).isNull()
                    ? uniqueIds.get(i).asString().trim() : null;
            r.add(new CadastroDaEstacao.Responsavel(id == null || id.isNull() ? null : numero(id.asString()), u));
        }
        return r;
    }

    private static <T> List<T> lista(JsonNode j, String campo, Function<JsonNode, T> converter) {
        JsonNode lista = j.get(campo);
        if (lista == null || !lista.isArray()) {
            return List.of();
        }
        List<T> r = new ArrayList<>();
        for (JsonNode item : lista) {
            if (item != null && item.isObject()) {
                r.add(converter.apply(item));
            }
        }
        return r;
    }

    static LocalDateTime data(String valor) {
        if (vazio(valor)) {
            return null;
        }
        try {
            return LocalDateTime.ofInstant(new SimpleDateFormat(FORMATO_DATA).parse(valor.trim()).toInstant(),
                    ZoneId.systemDefault());
        } catch (java.text.ParseException e) {
            return null;
        }
    }

    /** Aceita o formato do Core, epoch em ms, ISO local ou ISO com fuso. Sem data, o acesso não grava. */
    static LocalDateTime dataAcesso(String valor) {
        if (vazio(valor) || "null".equalsIgnoreCase(valor.trim())) {
            return null;
        }
        String v = valor.trim();
        LocalDateTime d = data(v);
        if (d != null) {
            return d;
        }
        try {
            long epoch = Long.parseLong(v);
            return epoch > 0 ? LocalDateTime.ofInstant(Instant.ofEpochMilli(epoch), ZoneId.systemDefault()) : null;
        } catch (NumberFormatException ignored) {
            // outro formato
        }
        try {
            return LocalDateTime.parse(v);
        } catch (RuntimeException ignored) {
            // outro formato
        }
        try {
            return LocalDateTime.ofInstant(Instant.parse(v), ZoneId.systemDefault());
        } catch (RuntimeException e) {
            log.info("uploadVisitantes: dataAcesso não reconhecida, acesso ignorado: {}", v);
            return null;
        }
    }

    private static String texto(JsonNode j, String campo) {
        JsonNode v = j.get(campo);
        return v == null || v.isNull() ? null : v.asString();
    }

    private static String aparado(String s) {
        return s == null ? null : s.trim();
    }

    private static Long numero(String valor) {
        if (vazio(valor) || "null".equalsIgnoreCase(valor.trim())) {
            return null;
        }
        try {
            return Long.parseLong(valor.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer inteiro(String valor) {
        Long l = numero(valor);
        return l == null ? null : l.intValue();
    }

    private static byte[] base64(String valor) {
        if (vazio(valor) || "null".equalsIgnoreCase(valor.trim())) {
            return null;
        }
        try {
            return Base64.getMimeDecoder().decode(valor.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean vazio(String s) {
        return s == null || s.trim().isEmpty();
    }
}
