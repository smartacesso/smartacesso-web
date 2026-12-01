package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.usecase.totem.AprovarSolicitacaoTotemUseCase;
import br.com.startjob.acesso.core.usecase.totem.ContarAprovacoesTotemPendentesUseCase;
import br.com.startjob.acesso.core.usecase.totem.ListarAprovacoesTotemPendentesUseCase;
import br.com.startjob.acesso.core.usecase.totem.RecusarSolicitacaoTotemUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.AprovacaoTotemPendenteResponse;
import br.com.startjob.acesso.entrypoint.api.dto.ContagemAprovacoesTotemResponse;
import br.com.startjob.acesso.entrypoint.api.dto.PageResponse;
import br.com.startjob.acesso.entrypoint.api.dto.RecusarSolicitacaoTotemRequest;
import br.com.startjob.acesso.entrypoint.api.dto.ResultadoDecisaoTotemResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/aprovacoes-totem")
@Tag(name = "Aprovação Totem Controller", description = "Endpoints para gestão de solicitações pendentes de aprovação do totem")
public class AprovacaoTotemController {

    private final ListarAprovacoesTotemPendentesUseCase listarAprovacoesTotemPendentesUseCase;
    private final ContarAprovacoesTotemPendentesUseCase contarAprovacoesTotemPendentesUseCase;
    private final AprovarSolicitacaoTotemUseCase aprovarSolicitacaoTotemUseCase;
    private final RecusarSolicitacaoTotemUseCase recusarSolicitacaoTotemUseCase;

    @Operation(summary = "Lista solicitações pendentes de aprovação do totem de forma paginada")
    @GetMapping
    public ResponseEntity<PageResponse<AprovacaoTotemPendenteResponse>> listarPendentes(Pageable pageable) {
        log.info("Listando solicitações pendentes de aprovação do totem - pageable: {}", pageable);

        PageResponse<AprovacaoTotemPendenteResponse> page = PageResponse.from(
                listarAprovacoesTotemPendentesUseCase.execute(pageable)
                        .map(AprovacaoTotemPendenteResponse::fromDomain)
        );

        return ResponseEntity.ok(page);
    }

    @Operation(summary = "Retorna a quantidade de solicitações pendentes de aprovação do totem")
    @GetMapping("/pendentes/count")
    public ResponseEntity<ContagemAprovacoesTotemResponse> contarPendentes() {
        log.info("Contando solicitações pendentes de aprovação do totem");

        long quantidadePendentes = contarAprovacoesTotemPendentesUseCase.execute();

        return ResponseEntity.ok(new ContagemAprovacoesTotemResponse(quantidadePendentes));
    }

    @Operation(summary = "Aprova uma solicitação pendente de visitante do totem")
    @PostMapping("/{id}/aprovar")
    public ResponseEntity<ResultadoDecisaoTotemResponse> aprovar(@PathVariable Long id) {
        log.info("Aprovando solicitação pendente do totem - id: {}", id);

        ResultadoDecisaoTotem resultado = aprovarSolicitacaoTotemUseCase.execute(id);

        return ResponseEntity.ok(ResultadoDecisaoTotemResponse.fromDomain(resultado));
    }

    @Operation(summary = "Recusa uma solicitação pendente de visitante do totem")
    @PostMapping("/{id}/recusar")
    public ResponseEntity<ResultadoDecisaoTotemResponse> recusar(
            @PathVariable Long id,
            @Valid @RequestBody RecusarSolicitacaoTotemRequest request
    ) {
        log.info("Recusando solicitação pendente do totem - id: {}", id);

        ResultadoDecisaoTotem resultado = recusarSolicitacaoTotemUseCase.execute(id, request.motivoRecusa());

        return ResponseEntity.ok(ResultadoDecisaoTotemResponse.fromDomain(resultado));
    }
}
