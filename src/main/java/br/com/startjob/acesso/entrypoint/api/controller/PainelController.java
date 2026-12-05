package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.usecase.relatorio.ConsultarPainelUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.PainelResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/painel")
@Tag(name = "Painel", description = "Indicadores do dia para a tela inicial")
public class PainelController {

    private final ConsultarPainelUseCase consultarPainelUseCase;

    @Operation(summary = "Indicadores do dia comparados com o mesmo dia da semana nas 4 semanas anteriores")
    @GetMapping
    public ResponseEntity<PainelResponse> resumo(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return ResponseEntity.ok(PainelResponse.from(consultarPainelUseCase.execute(data)));
    }
}
