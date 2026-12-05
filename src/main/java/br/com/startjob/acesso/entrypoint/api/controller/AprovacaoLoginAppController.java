package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.usecase.loginapp.AprovacaoLoginAppUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Aprovação das solicitações de login do aplicativo. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/aprovacoes-login-app")
@Tag(name = "Aprovação de login do app", description = "Solicitações de acesso ao aplicativo do morador")
public class AprovacaoLoginAppController {

    private final AprovacaoLoginAppUseCase useCase;

    public record AprovarRequest(Long idPedestre, PerfilAcessoApp perfil) {
    }

    public record RecusarRequest(String motivo) {
    }

    @Operation(summary = "Solicitações pendentes, das mais antigas para as mais novas")
    @GetMapping
    public ResponseEntity<PageResponse<AprovacaoLoginAppUseCase.Solicitacao>> pendentes(Pageable pageable) {
        return ResponseEntity.ok(PageResponse.from(useCase.pendentes(pageable)));
    }

    @Operation(summary = "Quantas solicitações estão pendentes (para o aviso do menu)")
    @GetMapping("/pendentes/count")
    public ResponseEntity<Map<String, Long>> contar() {
        return ResponseEntity.ok(Map.of("total", useCase.contarPendentes()));
    }

    @Operation(summary = "Aprova: grava o login no cadastro escolhido, com o perfil escolhido")
    @PostMapping("/{id}/aprovar")
    public ResponseEntity<Void> aprovar(@PathVariable Long id, @RequestBody AprovarRequest request) {
        useCase.aprovar(id, request.idPedestre(), request.perfil());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Recusa com o motivo informado")
    @PostMapping("/{id}/recusar")
    public ResponseEntity<Void> recusar(@PathVariable Long id, @RequestBody RecusarRequest request) {
        useCase.recusar(id, request.motivo());
        return ResponseEntity.noContent().build();
    }
}
