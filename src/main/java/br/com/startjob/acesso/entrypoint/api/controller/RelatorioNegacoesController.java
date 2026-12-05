package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.usecase.relatorio.RelatorioNegacoesUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.RelatorioNegacoesResponse;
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

/** Negações do período. A lista das negações é o relatório de acessos com {@code tipo=INATIVO}. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/relatorios/negacoes")
@Tag(name = "Relatório de negações", description = "Por motivo, equipamento e pessoa, com a taxa de negação")
public class RelatorioNegacoesController {

    private final RelatorioNegacoesUseCase relatorioNegacoesUseCase;

    @Operation(summary = "Totais de negação: série com a taxa, motivos, equipamentos e quem mais foi negado")
    @GetMapping
    public ResponseEntity<RelatorioNegacoesResponse> resumo(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String sentido,
            @RequestParam(required = false) String equipamento,
            @RequestParam(required = false) String origem,
            @RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) String nome) {
        return ResponseEntity.ok(RelatorioNegacoesResponse.from(relatorioNegacoesUseCase.execute(
                RelatorioAcessoController.filtro(de, ate, null, sentido, equipamento, origem, empresaId, nome))));
    }
}
