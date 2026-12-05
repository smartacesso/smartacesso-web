package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.entrypoint.api.dto.ResponseServiceTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code /restful-services/login}, no contrato atual do legado (LoginApiService).
 *
 * <p>O legado removeu o login por GET (senha na URL e hash da senha na resposta): {@code GET /do} e
 * {@code GET /interno} respondem 405. O login passou a ser {@code POST /do}, {@code POST /estacao} e
 * {@code POST /station-refresh}, com JWT de estação. Esses três ainda não foram portados (Fase 4);
 * até lá as estações continuam autenticando no legado.
 */
@RestController
@RequestMapping("/restful-services/login")
@Tag(name = "Login desktop", description = "Contrato legado do login das estações")
public class LoginApiController {

    @GetMapping(value = "/action", produces = MediaType.TEXT_PLAIN_VALUE)
    @Operation(summary = "Health check do login desktop")
    public ResponseEntity<String> action() {
        return ResponseEntity.ok("working");
    }

    @GetMapping(value = "/do", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Removido no legado: use POST /login/do")
    public ResponseEntity<ResponseServiceTO> loginGetRemovido() {
        return metodoNaoPermitido("Use POST /login/do com JSON no corpo.");
    }

    @GetMapping(value = "/interno", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Removido no legado: use POST /login/do")
    public ResponseEntity<ResponseServiceTO> loginInternoGetRemovido() {
        return metodoNaoPermitido("Use POST /login/do.");
    }

    private static ResponseEntity<ResponseServiceTO> metodoNaoPermitido(String mensagem) {
        // Mesmo envelope do legado: status é o texto do HTTP status do JAX-RS ("Method Not Allowed").
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ResponseServiceTO(HttpStatus.METHOD_NOT_ALLOWED.getReasonPhrase(), mensagem, null));
    }
}
