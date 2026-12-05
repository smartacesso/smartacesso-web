package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.usecase.relatorio.ConsultarOcupacaoUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.OcupacaoResponse;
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
@RequestMapping("/api/v1/relatorios/ocupacao")
@Tag(name = "Relatório de ocupação", description = "Pessoas dentro por hora do dia")
public class RelatorioOcupacaoController {

    private final ConsultarOcupacaoUseCase consultarOcupacaoUseCase;

    @Operation(summary = "Pessoas dentro em cada hora do dia, comparado com as 4 semanas anteriores")
    @GetMapping
    public ResponseEntity<OcupacaoResponse> doDia(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
            @RequestParam(required = false) OrigemAcesso origem,
            @RequestParam(required = false) Long empresaId) {
        return ResponseEntity.ok(OcupacaoResponse.from(consultarOcupacaoUseCase.execute(data, origem, empresaId)));
    }
}
