package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.usecase.estacao.RegistrarBatimentoEstacaoUseCase;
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

/**
 * Batimento que o Core da estação manda a cada minuto (DesktopApiService.heartbeat do legado). A estação
 * é o sub do JWT; o corpo traz nome, Core/TopData no ar, catracas ("nome:ESTADO;..."), cursores de
 * sincronismo e indicadores.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/access")
@Tag(name = "API da estação: saúde", description = "Batimento da estação")
public class HeartbeatEstacaoController {

    private final RegistrarBatimentoEstacaoUseCase useCase;

    @Operation(summary = "Registra o batimento da estação")
    @PostMapping(value = "/heartbeat", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> heartbeat(@RequestBody(required = false) JsonNode corpo,
                                            @AuthenticationPrincipal StationPrincipal estacao) {
        if (estacao == null || estacao.clienteId() == null || estacao.usuarioOuEstacaoId() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Estação ausente");
        }
        try {
            JsonNode j = corpo == null || !corpo.isObject() ? null : corpo;
            useCase.registrar(estacao.clienteId(), estacao.usuarioOuEstacaoId(),
                    new RegistrarBatimentoEstacaoUseCase.Batimento(
                            texto(j, "nome"),
                            booleano(j, "coreOnline", true),
                            booleano(j, "topdataOnline", false),
                            j != null && j.has("catracas") && !j.get("catracas").isNull() ? j.get("catracas").asString() : "",
                            longo(j, "syncPedestreEpoch"), longo(j, "syncLogEpoch"), inteiro(j, "syncIntervaloMin"),
                            longo(j, "ultimoEventoHikEpoch"), inteiro(j, "qtdNaoGirou"),
                            texto(j, "versaoCore"), longo(j, "relogioEpoch"),
                            longo(j, "pendCadastros"), longo(j, "pendAcessos"), longo(j, "pendConsumoCredito"),
                            longo(j, "semUniqueId"),
                            j != null && j.has("tempoRealConectado") && !j.get("tempoRealConectado").isNull()
                                    ? j.get("tempoRealConectado").asBoolean() : null));
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body("{\"ok\":true}");
        } catch (RuntimeException e) {
            log.error("Erro em /access/heartbeat", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.TEXT_PLAIN)
                    .body(e.getMessage());
        }
    }

    private static String texto(JsonNode j, String campo) {
        return j == null || !j.has(campo) || j.get(campo).isNull() ? null : j.get(campo).asString();
    }

    private static boolean booleano(JsonNode j, String campo, boolean padrao) {
        return j == null || !j.has(campo) || j.get(campo).isNull() ? padrao : j.get(campo).asBoolean();
    }

    private static Long longo(JsonNode j, String campo) {
        if (j == null || !j.has(campo) || j.get(campo).isNull()) {
            return null;
        }
        JsonNode v = j.get(campo);
        if (v.isNumber()) {
            return v.asLong();
        }
        try {
            return Long.parseLong(v.asString().trim());
        } catch (NumberFormatException e) {
            return 0L; // optLong do org.json devolve 0 para valor inválido
        }
    }

    private static Integer inteiro(JsonNode j, String campo) {
        Long l = longo(j, campo);
        return l == null ? null : l.intValue();
    }
}
