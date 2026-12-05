package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.relatorio.RelatorioLiberacoesUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.AcessoLinhaResponse;
import br.com.startjob.acesso.entrypoint.api.dto.PageResponse;
import br.com.startjob.acesso.entrypoint.api.dto.RelatorioLiberacoesResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Liberações manuais e pedidos de exceção. O período vai de {@code de} até {@code ate}, inclusive. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/relatorios/liberacoes")
@Tag(name = "Relatório de liberações manuais", description = "Liberações do operador e pedidos de exceção")
public class RelatorioLiberacoesController {

    private final RelatorioLiberacoesUseCase relatorioLiberacoesUseCase;

    @Operation(summary = "Totais das liberações manuais e dos pedidos de exceção do período")
    @GetMapping
    public ResponseEntity<RelatorioLiberacoesResponse> resumo(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String equipamento) {
        validar(de, ate);
        return ResponseEntity.ok(RelatorioLiberacoesResponse.from(relatorioLiberacoesUseCase.execute(
                de.atStartOfDay(), ate.plusDays(1).atStartOfDay(), vazioParaNulo(equipamento))));
    }

    @Operation(summary = "Liberações manuais paginadas, da mais recente para a mais antiga")
    @GetMapping("/lista")
    public ResponseEntity<PageResponse<AcessoLinhaResponse>> lista(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String equipamento,
            Pageable pageable) {
        validar(de, ate);
        return ResponseEntity.ok(PageResponse.from(relatorioLiberacoesUseCase.lista(de.atStartOfDay(),
                ate.plusDays(1).atStartOfDay(), vazioParaNulo(equipamento), pageable).map(AcessoLinhaResponse::from)));
    }

    private static void validar(LocalDate de, LocalDate ate) {
        if (ate.isBefore(de)) {
            throw new BusinessException("A data final deve ser igual ou depois da inicial.");
        }
    }

    private static String vazioParaNulo(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
