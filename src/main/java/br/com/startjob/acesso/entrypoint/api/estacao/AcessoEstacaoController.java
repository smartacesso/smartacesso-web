package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.acesso.LogAcessoEstacao;
import br.com.startjob.acesso.core.usecase.acesso.RegistrarAcessosEstacaoUseCase;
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

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Acessos que a estação sobe (DesktopApiService.registerlog do legado): lista JSON com idLoggedUser,
 * idPedestrian, accessDate (epoch ms), status, location, reason, direction, equipament, bloquearSaida,
 * cartaoAcessoRecebido e pedestreUniqueId. Resposta em texto, como o legado.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/access")
@Tag(name = "API da estação: acessos", description = "Logs de acesso que a estação envia para a web")
public class AcessoEstacaoController {

    private static final String OK = "See status code.";

    private final RegistrarAcessosEstacaoUseCase useCase;

    @Operation(summary = "Recebe os acessos da estação",
            description = "Itens sem idLoggedUser, accessDate ou status são ignorados. Reenvio do mesmo acesso "
                    + "não duplica; o giro com a mesma data completa o NÃO GIROU ou o INDEFINIDO.")
    @PostMapping(value = "/registerlog", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> registerlog(@RequestBody JsonNode corpo,
                                              @AuthenticationPrincipal StationPrincipal estacao) {
        if (corpo == null || !corpo.isArray() || corpo.isEmpty()) {
            return ResponseEntity.badRequest().body(OK);
        }
        try {
            List<LogAcessoEstacao> logs = new ArrayList<>();
            for (JsonNode item : corpo) {
                LogAcessoEstacao log = paraLog(item);
                if (log != null) {
                    logs.add(log);
                }
            }
            useCase.registrar(estacao.clienteId(), logs);
            return ResponseEntity.ok(OK);
        } catch (RuntimeException e) {
            log.error("Erro em /access/registerlog", e);
            Throwable raiz = e;
            while (raiz.getCause() != null) {
                raiz = raiz.getCause();
            }
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(raiz.getMessage() != null ? raiz.getMessage() : raiz.getClass().getSimpleName());
        }
    }

    /** Como o legado: sem idLoggedUser, accessDate ou status o item é pulado. */
    static LogAcessoEstacao paraLog(JsonNode item) {
        if (item == null || !item.isObject()) {
            return null;
        }
        String usuario = texto(item, "idLoggedUser");
        String data = texto(item, "accessDate");
        String status = texto(item, "status");
        if (vazio(usuario) || vazio(data) || vazio(status)) {
            return null;
        }
        // A coluna DATA não guarda milissegundos e o MySQL arredondaria (09:07:07.6 vira 09:07:08).
        // Cortar no segundo deixa igual ao que a estação mostra e permite reconhecer o reenvio.
        LocalDateTime quando = LocalDateTime.ofInstant(Instant.ofEpochMilli(Long.parseLong(data.trim())),
                ZoneId.systemDefault()).truncatedTo(ChronoUnit.SECONDS);
        String local = item.has("location") ? texto(item, "location") : "--";
        JsonNode bloquear = item.get("bloquearSaida");
        return new LogAcessoEstacao(
                numero(texto(item, "idPedestrian")),
                texto(item, "pedestreUniqueId"),
                quando, status, local, texto(item, "reason"), texto(item, "direction"),
                texto(item, "equipament"),
                bloquear == null || bloquear.isNull() ? null : bloquear.asBoolean(),
                texto(item, "cartaoAcessoRecebido"),
                numero(usuario));
    }

    private static String texto(JsonNode item, String campo) {
        JsonNode v = item.get(campo);
        return v == null || v.isNull() ? null : v.asString();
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

    private static boolean vazio(String s) {
        return s == null || s.isEmpty();
    }
}
