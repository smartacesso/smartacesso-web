package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.relatorio.RelatorioVisitantes;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.relatorio.RelatorioVisitantesUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/relatorios/visitantes")
@Tag(name = "Relatório de visitantes", description = "Visitas por período, empresa visitada, tempo médio e recorrentes")
public class RelatorioVisitantesController {

    private final RelatorioVisitantesUseCase useCase;

    @Operation(summary = "Visitas do período (yyyy-MM-dd, até 93 dias); sem datas, os últimos 7 dias")
    @GetMapping
    public ResponseEntity<RelatorioVisitantes> visitantes(@RequestParam(required = false) String inicio,
                                                          @RequestParam(required = false) String fim,
                                                          @RequestParam(required = false) Long empresaId) {
        return ResponseEntity.ok(useCase.execute(dia(inicio), dia(fim), empresaId));
    }

    private static LocalDate dia(String v) {
        try {
            return v == null || v.isBlank() ? null : LocalDate.parse(v.trim());
        } catch (DateTimeParseException e) {
            throw new BusinessException("Data inválida. Use o formato aaaa-mm-dd.");
        }
    }
}
