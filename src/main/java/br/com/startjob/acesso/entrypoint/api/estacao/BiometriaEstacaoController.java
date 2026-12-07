package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.usecase.pedestre.BiometriaEstacaoUseCase;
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
import java.util.Base64;
import java.util.List;

/**
 * Digitais da estação (saveBiometry e deleteOneBiometry do legado). saveBiometry recebe a lista do
 * BiometricUploadToWeb do Core: idUser, finger, template e sample em Base64 e uniqueId.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/access")
@Tag(name = "API da estação: digitais", description = "Digitais cadastradas e apagadas na portaria")
public class BiometriaEstacaoController {

    private static final String OK = "See status code.";

    private final BiometriaEstacaoUseCase useCase;

    @Operation(summary = "Grava digitais da portaria",
            description = "Digital de pedestre que não é do cliente, com id provisório da estação ou sem dedo "
                    + "reconhecido é ignorada. A mesma digital não duplica.")
    @PostMapping(value = "/saveBiometry", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> saveBiometry(@RequestBody(required = false) JsonNode corpo,
                                               @AuthenticationPrincipal StationPrincipal estacao) {
        if (corpo == null || !corpo.isArray() || corpo.isEmpty()) {
            return ResponseEntity.badRequest().body(OK);
        }
        try {
            List<BiometriaEstacaoUseCase.Digital> digitais = new ArrayList<>();
            for (JsonNode d : corpo) {
                if (d != null && d.isObject()) {
                    digitais.add(new BiometriaEstacaoUseCase.Digital(numero(texto(d, "idUser")), texto(d, "uniqueId"),
                            texto(d, "finger"), base64(texto(d, "template")), base64(texto(d, "sample"))));
                }
            }
            useCase.gravar(estacao.clienteId(), digitais);
            return ResponseEntity.ok(OK);
        } catch (RuntimeException e) {
            log.error("Erro em /access/saveBiometry", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(OK);
        }
    }

    @Operation(summary = "Apaga uma digital do pedestre (pelo template)")
    @PostMapping(value = "/deleteOneBiometry", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> deleteOneBiometry(@RequestBody(required = false) JsonNode corpo,
                                                    @AuthenticationPrincipal StationPrincipal estacao) {
        Long id = corpo == null ? null : numero(texto(corpo, "idPedestrian"));
        byte[] template = corpo == null ? null : base64(texto(corpo, "template"));
        if (id == null || id <= 0 || template == null || template.length == 0) {
            return ResponseEntity.badRequest().body("Digital invalida.");
        }
        try {
            useCase.apagar(estacao.clienteId(), id, template);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            log.error("Erro em /access/deleteOneBiometry", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    private static String texto(JsonNode j, String campo) {
        JsonNode v = j.get(campo);
        return v == null || v.isNull() ? null : v.asString();
    }

    private static Long numero(String valor) {
        if (valor == null || valor.isBlank() || "null".equalsIgnoreCase(valor.trim())) {
            return null;
        }
        try {
            return Long.parseLong(valor.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static byte[] base64(String valor) {
        if (valor == null || valor.isBlank() || "null".equalsIgnoreCase(valor.trim())) {
            return null;
        }
        try {
            return Base64.getMimeDecoder().decode(valor.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
