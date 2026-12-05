package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.relatorio.RelatorioRefeicoes;
import br.com.startjob.acesso.core.usecase.relatorio.RelatorioRefeicoesUseCase;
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
@RequestMapping("/api/v1/relatorios/refeicoes")
@Tag(name = "Relatório de refeições", description = "Refeições por empresa, pelas faixas de horário da empresa")
public class RelatorioRefeicoesController {

    private final RelatorioRefeicoesUseCase useCase;

    @Operation(summary = "Refeições do período (de e ate inclusive) para a empresa")
    @GetMapping
    public ResponseEntity<RelatorioRefeicoes> refeicoes(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) Long empresaId) {
        return ResponseEntity.ok(useCase.execute(de, ate, empresaId));
    }
}
