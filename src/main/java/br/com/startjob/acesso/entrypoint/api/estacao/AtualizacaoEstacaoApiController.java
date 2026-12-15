package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.estacao.AtualizacaoEstacao;
import br.com.startjob.acesso.core.usecase.estacao.AtualizacaoEstacaoUseCase;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Atualização automática, lado da estação (JWT de estação). O Core informa a versão instalada; se houver uma
 * mais nova publicada para ela, baixa o instalador e confere o SHA-256 antes de instalar.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/access")
@Tag(name = "API da estação: atualização", description = "Versão publicada e download do instalador")
public class AtualizacaoEstacaoApiController {

    private final AtualizacaoEstacaoUseCase useCase;

    public record VersaoDisponivel(String versao, String sha256, long tamanho) {
    }

    @Operation(summary = "Versão mais nova publicada para esta estação (204 se está em dia)")
    @GetMapping(value = "/atualizacao-estacao", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<VersaoDisponivel> versao(@RequestParam(required = false) String versao,
                                                   @AuthenticationPrincipal StationPrincipal estacao) {
        if (estacao == null || estacao.clienteId() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return useCase.paraEstacao(estacao.clienteId(), estacao.usuarioOuEstacaoId(), versao)
                .map(AtualizacaoEstacaoApiController::resposta)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    private static ResponseEntity<VersaoDisponivel> resposta(AtualizacaoEstacao a) {
        return ResponseEntity.ok(new VersaoDisponivel(a.versao(), a.sha256(), a.tamanho()));
    }

    @Operation(summary = "Baixa o instalador publicado para esta estação")
    @GetMapping("/atualizacao-estacao/arquivo")
    public ResponseEntity<Resource> arquivo(@AuthenticationPrincipal StationPrincipal estacao) {
        if (estacao == null || estacao.clienteId() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return useCase.arquivoParaEstacao(estacao.clienteId(), estacao.usuarioOuEstacaoId())
                .<ResponseEntity<Resource>>map(p -> ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"SmartAcesso-Setup.exe\"")
                        .body(new FileSystemResource(p)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
