package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.relatorio.RelatorioPermanencia;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.relatorio.RelatorioPermanenciaUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/relatorios/permanencia")
@Tag(name = "Relatório de permanência", description = "Tempo dentro no mês por pessoa, com cota e saldo")
public class RelatorioPermanenciaController {

    private final RelatorioPermanenciaUseCase useCase;

    @Operation(summary = "Permanência do mês (yyyy-MM); sem mês, o atual")
    @GetMapping
    public ResponseEntity<RelatorioPermanencia> permanencia(@RequestParam(required = false) String mes,
                                                            @RequestParam(required = false) Long empresaId) {
        YearMonth m;
        try {
            m = mes == null || mes.isBlank() ? null : YearMonth.parse(mes.trim());
        } catch (DateTimeParseException e) {
            throw new BusinessException("Mês inválido. Use o formato aaaa-mm.");
        }
        return ResponseEntity.ok(useCase.execute(m, empresaId));
    }
}
