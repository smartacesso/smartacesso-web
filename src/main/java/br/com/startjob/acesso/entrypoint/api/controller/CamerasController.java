package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.usecase.camera.ComandosCamerasUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/cameras")
@Tag(name = "Câmeras", description = "Situação do Hikvision na estação e comandos às câmeras")
public class CamerasController {

    private final ComandosCamerasUseCase useCase;

    public record ComandoRequest(LocalDate dataInicio, LocalDate dataFim, List<String> dispositivos) {
    }

    @Operation(summary = "Estação conectada, Hikvision online e câmeras do inventário")
    @GetMapping
    public ResponseEntity<ComandosCamerasUseCase.Situacao> situacao() {
        return ResponseEntity.ok(useCase.situacao());
    }

    @Operation(summary = "Pede à estação principal o inventário de câmeras")
    @PostMapping("/inventario")
    public ResponseEntity<ComandosCamerasUseCase.Resposta> inventario() {
        return ResponseEntity.ok(useCase.atualizarInventario());
    }

    @Operation(summary = "Comando geral: sincronizar-faces, reconfigurar-listeners, sincronizar-horarios, "
            + "atualizar-fotos, limpar-erros, remover-visitantes")
    @PostMapping("/comandos/{acao}")
    public ResponseEntity<ComandosCamerasUseCase.Resposta> geral(@PathVariable String acao,
                                                                 @RequestBody(required = false) ComandoRequest r) {
        return ResponseEntity.ok(useCase.geral(acao, r == null ? null : r.dataInicio(),
                r == null ? null : r.dataFim(), r == null ? null : r.dispositivos()));
    }

    @Operation(summary = "Comando a uma câmera: liberar, testar, reconfigurar-listener")
    @PostMapping("/{devIndex}/{acao}")
    public ResponseEntity<ComandosCamerasUseCase.Resposta> daCamera(@PathVariable String devIndex,
                                                                    @PathVariable String acao) {
        return ResponseEntity.ok(useCase.daCamera(acao, devIndex));
    }
}
