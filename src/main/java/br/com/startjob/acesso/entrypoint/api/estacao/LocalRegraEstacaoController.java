package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.gateway.LocalRegraEstacaoGateway;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Locais e regras que a estação sobe (uploadLocais e uploadRegras do legado). O cliente é sempre o do token:
 * item que diz ser de outro cliente é recusado.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/access")
@Tag(name = "API da estação: locais e regras", description = "Locais e vínculos de regra enviados pela portaria")
public class LocalRegraEstacaoController {

    private static final String OK = "See status code.";

    private final LocalRegraEstacaoGateway gateway;

    @Operation(summary = "Grava os locais da estação, com as câmeras Hikvision",
            description = "Local sem nome, sem UUID ou de outro cliente: 400, como no legado.")
    @PostMapping(value = "/uploadLocais", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> uploadLocais(@RequestBody(required = false) JsonNode corpo,
                                               @AuthenticationPrincipal StationPrincipal estacao) {
        if (corpo == null || !corpo.isArray() || corpo.isEmpty()) {
            return ResponseEntity.badRequest().body("JSON vazio");
        }
        try {
            for (JsonNode l : corpo) {
                String nome = texto(l, "nome");
                String uuid = texto(l, "uuid");
                Long idCliente = numero(texto(l, "idCliente"));
                if (nome == null || nome.isBlank() || uuid == null || uuid.isBlank()
                        || !estacao.clienteId().equals(idCliente)) {
                    return ResponseEntity.badRequest().body(String.format(
                            "Local invalido: nome: %s, uuid: %s, idCliente: %s", nome, uuid, idCliente));
                }
                String removido = texto(l, "removido");
                gateway.gravarLocal(estacao.clienteId(), uuid, nome,
                        removido == null ? null : Boolean.valueOf(removido), cameras(l.get("hikvisionDeviceNames")));
            }
            return ResponseEntity.ok(OK);
        } catch (RuntimeException e) {
            log.error("Erro em /access/uploadLocais", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(OK);
        }
    }

    @Operation(summary = "Atualiza plano e template das regras que a estação conhece",
            description = "Regra achada pelo unique id ou pelo id, no cliente do token. Erro num item não "
                    + "impede os outros.")
    @PostMapping(value = "/uploadRegras", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> uploadRegras(@RequestBody(required = false) JsonNode corpo,
                                               @AuthenticationPrincipal StationPrincipal estacao) {
        if (corpo == null || !corpo.isArray() || corpo.isEmpty()) {
            return ResponseEntity.badRequest().body(OK);
        }
        for (JsonNode r : corpo) {
            try {
                gateway.atualizarRegra(estacao.clienteId(), numero(texto(r, "id")), texto(r, "uniqueId"),
                        inteiro(texto(r, "idPlano")), inteiro(texto(r, "idTemplate")));
            } catch (RuntimeException e) {
                log.error("Erro em /access/uploadRegras", e);
            }
        }
        return ResponseEntity.ok(OK);
    }

    private static List<String> cameras(JsonNode lista) {
        if (lista == null || !lista.isArray()) {
            return null;
        }
        List<String> r = new ArrayList<>();
        for (JsonNode c : lista) {
            if (c != null && !c.isNull()) {
                r.add(c.asString());
            }
        }
        return r;
    }

    private static String texto(JsonNode j, String campo) {
        JsonNode v = j == null ? null : j.get(campo);
        return v == null || v.isNull() ? null : v.asString();
    }

    private static Long numero(String valor) {
        if (valor == null || valor.isBlank()) {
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
}
