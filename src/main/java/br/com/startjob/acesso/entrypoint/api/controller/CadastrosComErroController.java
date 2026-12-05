package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.usecase.cadastroerro.CadastrosComErroUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/** Cadastros que falharam ao gravar ou ao enviar a face às estações. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/cadastros-erro")
@Tag(name = "Cadastros com erro", description = "Fila de cadastros com falha: reprocessar, refazer ou descartar")
public class CadastrosComErroController {

    private final CadastrosComErroUseCase useCase;

    public record CadastroComErroResponse(Long id, LocalDateTime criadoEm, String origem, Long idPedestre,
                                          TipoPedestre tipoPedestre, String nome, String cpf, String empresa,
                                          String motivo, boolean podeReprocessar, String fotoBase64) {
        static CadastroComErroResponse from(CadastrosComErroUseCase.CadastroComErro c) {
            return new CadastroComErroResponse(c.id(), c.criadoEm(), c.origem(), c.idPedestre(), c.tipoPedestre(),
                    c.nome(), c.cpf(), c.empresa(), c.motivo(), c.podeReprocessar(),
                    c.foto() == null || c.foto().length == 0 ? null : Base64.getEncoder().encodeToString(c.foto()));
        }
    }

    @Operation(summary = "Cadastros com erro, dos mais novos para os mais antigos")
    @GetMapping
    public ResponseEntity<List<CadastroComErroResponse>> listar() {
        return ResponseEntity.ok(useCase.listar().stream().map(CadastroComErroResponse::from).toList());
    }

    @Operation(summary = "Quantos cadastros estão com erro (para o aviso do menu)")
    @GetMapping("/count")
    public ResponseEntity<Map<String, Long>> contar() {
        return ResponseEntity.ok(Map.of("total", useCase.contar()));
    }

    @Operation(summary = "Reenvia às estações os cadastros com pessoa gravada (precisa de estação conectada)")
    @PostMapping("/reprocessar")
    public ResponseEntity<CadastrosComErroUseCase.ResultadoReprocessamento> reprocessar() {
        return ResponseEntity.ok(useCase.reprocessar());
    }

    @Operation(summary = "Descarta o erro e exclui (logicamente) a pessoa criada pela metade")
    @PostMapping("/{id}/descartar")
    public ResponseEntity<Void> descartar(@PathVariable Long id) {
        useCase.descartar(id);
        return ResponseEntity.noContent().build();
    }
}
