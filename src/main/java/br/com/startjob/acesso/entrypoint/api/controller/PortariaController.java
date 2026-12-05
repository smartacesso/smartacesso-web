package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.usecase.relatorio.ConsultarPortariaUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.PortariaResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/portaria")
@Tag(name = "Portaria", description = "Portaria ao vivo")
public class PortariaController {

    private final ConsultarPortariaUseCase consultarPortariaUseCase;

    @Operation(summary = "Quem está dentro, entradas sem saída, negações de hoje e não girou")
    @GetMapping
    public ResponseEntity<PortariaResponse> agora() {
        return ResponseEntity.ok(PortariaResponse.from(consultarPortariaUseCase.execute()));
    }
}
