package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.local.Local;
import br.com.startjob.acesso.core.usecase.local.LocaisUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/locais")
@Tag(name = "Locais", description = "Locais da portaria e as câmeras de cada um")
public class LocalController {

    private final LocaisUseCase useCase;

    public record SalvarLocalRequest(Long id, String nome, List<String> cameras) {
    }

    @Operation(summary = "Locais ativos, com câmeras e quantas pessoas apontam para cada um")
    @GetMapping
    public ResponseEntity<List<Local>> listar(@RequestParam(required = false) String nome) {
        return ResponseEntity.ok(useCase.listar(nome));
    }

    @Operation(summary = "Cria ou altera um local e avisa as estações")
    @PostMapping
    public ResponseEntity<Local> salvar(@RequestBody SalvarLocalRequest request) {
        return ResponseEntity.ok(useCase.salvar(request.id(), request.nome(), request.cameras()));
    }

    @Operation(summary = "Exclui (logicamente) um local e avisa as estações")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        useCase.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
