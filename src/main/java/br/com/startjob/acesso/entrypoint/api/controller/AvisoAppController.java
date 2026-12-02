package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.usecase.avisoapp.ConsultaAvisoAppUseCase;
import br.com.startjob.acesso.core.usecase.avisoapp.SalvarAvisoAppUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.AvisoAppResponse;
import br.com.startjob.acesso.entrypoint.api.dto.SalvarAvisoAppRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
@RequestMapping("/api/v1/avisos-app")
@Tag(name = "Avisos do App Controller", description = "Endpoints para gerenciamento de avisos publicados no app mobile")
public class AvisoAppController {

    private final ConsultaAvisoAppUseCase consultaAvisoAppUseCase;
    private final SalvarAvisoAppUseCase salvarAvisoAppUseCase;

    @Operation(summary = "Busca um aviso do app pelo identificador")
    @GetMapping("/{id}")
    public ResponseEntity<AvisoAppResponse> buscarPorId(@PathVariable Long id) {
        log.info("Buscando aviso do app - id: {}", id);

        var aviso = consultaAvisoAppUseCase.buscarPorId(id);

        return ResponseEntity.ok(AvisoAppResponse.fromDomain(aviso));
    }

    @Operation(summary = "Cria ou edita um aviso do app")
    @PostMapping
    public ResponseEntity<AvisoAppResponse> salvarAviso(
            @Valid @RequestBody SalvarAvisoAppRequest request) {

        log.info("Salvando aviso do app - id: {}, titulo: {}", request.id(), request.titulo());

        boolean removerImagem = Boolean.TRUE.equals(request.removerImagem());
        var salvo = salvarAvisoAppUseCase.execute(request.toDomain(), removerImagem);

        return ResponseEntity.ok(AvisoAppResponse.fromDomain(salvo));
    }
}
