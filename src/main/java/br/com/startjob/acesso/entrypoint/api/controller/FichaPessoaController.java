package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.usecase.pedestre.ConsultarFichaPessoaUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.FichaPessoaResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/pedestres")
@Tag(name = "Ficha da pessoa", description = "Cadastro em leitura, regra atual, presença e frequência")
public class FichaPessoaController {

    private final ConsultarFichaPessoaUseCase consultarFicha;

    @Operation(summary = "Ficha da pessoa: cadastro, regra que vale hoje, avisos e acessos dos últimos 30 dias")
    @GetMapping("/{id}/ficha")
    public ResponseEntity<FichaPessoaResponse> ficha(@PathVariable Long id) {
        return ResponseEntity.ok(FichaPessoaResponse.from(consultarFicha.execute(id)));
    }
}
