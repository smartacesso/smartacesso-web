package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.usecase.totem.AprovarSolicitacaoTotemPublicaUseCase;
import br.com.startjob.acesso.core.usecase.totem.ConsultarSolicitacaoTotemPublicaUseCase;
import br.com.startjob.acesso.core.usecase.totem.RecusarSolicitacaoTotemPublicaUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.AprovacaoTotemPublicaResponse;
import br.com.startjob.acesso.entrypoint.api.dto.AprovarSolicitacaoTotemPublicaRequest;
import br.com.startjob.acesso.entrypoint.api.dto.RecusarSolicitacaoTotemPublicaRequest;
import br.com.startjob.acesso.entrypoint.api.dto.ResultadoDecisaoTotemResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/public/aprovacoes-totem")
@Tag(name = "Aprovação Totem Pública Controller", description = "Endpoints públicos para consulta e decisão de solicitações do totem via link com token")
public class AprovacaoTotemPublicController {

    private final ConsultarSolicitacaoTotemPublicaUseCase consultarSolicitacaoTotemPublicaUseCase;
    private final AprovarSolicitacaoTotemPublicaUseCase aprovarSolicitacaoTotemPublicaUseCase;
    private final RecusarSolicitacaoTotemPublicaUseCase recusarSolicitacaoTotemPublicaUseCase;

    @Operation(summary = "Consulta uma solicitação pendente de visitante do totem via link público (cliente + token)")
    @GetMapping
    public ResponseEntity<AprovacaoTotemPublicaResponse> consultar(
            @RequestParam("cliente") Long idCliente,
            @RequestParam("token") Long token
    ) {
        log.info("Consultando solicitação pública do totem - idCliente: {}", idCliente);

        CadastroExterno solicitacao = consultarSolicitacaoTotemPublicaUseCase.execute(idCliente, token);

        return ResponseEntity.ok(AprovacaoTotemPublicaResponse.fromDomain(solicitacao));
    }

    @Operation(summary = "Aprova uma solicitação pendente de visitante do totem via link público (cliente + token)")
    @PostMapping("/aprovar")
    public ResponseEntity<ResultadoDecisaoTotemResponse> aprovar(
            @Valid @RequestBody AprovarSolicitacaoTotemPublicaRequest request
    ) {
        log.info("Aprovando solicitação pública do totem - idCliente: {}", request.cliente());

        ResultadoDecisaoTotem resultado = aprovarSolicitacaoTotemPublicaUseCase.execute(
                request.cliente(),
                request.token()
        );

        return ResponseEntity.ok(ResultadoDecisaoTotemResponse.fromDomain(resultado));
    }

    @Operation(summary = "Recusa uma solicitação pendente de visitante do totem via link público (cliente + token + motivo)")
    @PostMapping("/recusar")
    public ResponseEntity<ResultadoDecisaoTotemResponse> recusar(
            @Valid @RequestBody RecusarSolicitacaoTotemPublicaRequest request
    ) {
        log.info("Recusando solicitação pública do totem - idCliente: {}", request.cliente());

        ResultadoDecisaoTotem resultado = recusarSolicitacaoTotemPublicaUseCase.execute(
                request.cliente(),
                request.token(),
                request.motivoRecusa()
        );

        return ResponseEntity.ok(ResultadoDecisaoTotemResponse.fromDomain(resultado));
    }
}
