package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.desktop.ComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoComandoDesktop;
import br.com.startjob.acesso.core.enumeration.TipoResultadoComandoDesktop;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Liberação pedida por uma estação secundária (releaseTurnstile do legado): o comando RELEASE_TURNSTILE vai
 * à estação principal pelo canal de comando, e é ela quem fala com o TopData. A decisão de acesso continua no
 * Core da principal.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/access")
@Tag(name = "API da estação: liberação", description = "Liberação de catraca pedida por estação secundária")
public class LiberacaoEstacaoController {

    static final String RELEASE_TURNSTILE = "RELEASE_TURNSTILE";

    private final DesktopSyncGateway desktopSyncGateway;

    @Operation(summary = "Pede à estação principal que libere a catraca",
            description = "200 liberada, 409 comando em andamento, 422 falha na principal, 503 principal offline.")
    @PostMapping(value = "/releaseTurnstile", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> releaseTurnstile(@RequestBody(required = false) JsonNode corpo,
                                                                @AuthenticationPrincipal StationPrincipal estacao) {
        JsonNode identificador = corpo == null ? null : corpo.get("identifier");
        String id = identificador == null || identificador.isNull() ? "" : identificador.asString().trim();
        if (id.isEmpty()) {
            return resposta(HttpStatus.BAD_REQUEST, false, "identifier e obrigatorio.");
        }
        ResultadoComandoDesktop r = desktopSyncGateway.enviarComandoPrincipal(estacao.clienteId(),
                ComandoDesktop.builder().action(RELEASE_TURNSTILE).identifier(id).build());
        if (r == null || r.tipo() == TipoResultadoComandoDesktop.DESCONECTADO) {
            return resposta(HttpStatus.SERVICE_UNAVAILABLE, false, "Estacao principal offline.");
        }
        if (r.tipo() == TipoResultadoComandoDesktop.BUSY) {
            return resposta(HttpStatus.CONFLICT, false, r.detalhe() != null ? r.detalhe() : "Comando em andamento.");
        }
        if (r.tipo() == TipoResultadoComandoDesktop.OK) {
            return resposta(HttpStatus.OK, true, r.detalhe() != null ? r.detalhe() : "Catraca liberada na estacao principal.");
        }
        return resposta(HttpStatus.UNPROCESSABLE_CONTENT, false, r.detalhe() != null ? r.detalhe() : "Falha ao liberar.");
    }

    @Operation(summary = "Pede a liberação de uma câmera Hikvision à estação dona dela",
            description = "deviceId (ou devIndex) vai pelo canal /ws/liberacao à estação que informou a câmera, ou "
                    + "à principal. 503 quando nenhuma estação do cliente está nesse canal.")
    @PostMapping(value = "/releaseHikivision", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> releaseHikivision(@RequestBody(required = false) JsonNode corpo,
                                                                 @AuthenticationPrincipal StationPrincipal estacao) {
        String device = texto(corpo, "deviceId");
        if (device.isEmpty()) {
            device = texto(corpo, "devIndex");
        }
        if (device.isEmpty()) {
            return resposta(HttpStatus.BAD_REQUEST, false, "deviceId e obrigatorio.");
        }
        if (!desktopSyncGateway.liberarHikivision(estacao.clienteId(), device)) {
            return resposta(HttpStatus.SERVICE_UNAVAILABLE, false, "Estacao principal offline (canal liberacao).");
        }
        return resposta(HttpStatus.OK, true, "Liberacao Hikvision enviada a estacao principal.");
    }

    private static String texto(JsonNode corpo, String campo) {
        JsonNode v = corpo == null ? null : corpo.get(campo);
        return v == null || v.isNull() ? "" : v.asString().trim();
    }

    private static ResponseEntity<Map<String, Object>> resposta(HttpStatus status, boolean ok, String mensagem) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("ok", ok);
        corpo.put("message", mensagem);
        return ResponseEntity.status(status).body(corpo);
    }
}
