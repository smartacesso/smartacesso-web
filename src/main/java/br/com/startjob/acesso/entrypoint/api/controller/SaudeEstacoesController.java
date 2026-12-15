package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.estacao.AvaliacaoSaude;
import br.com.startjob.acesso.core.usecase.relatorio.AvisoMemoriaBanco;
import br.com.startjob.acesso.core.usecase.relatorio.ConsultarSaudeEstacoesUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.SaudeEstacoesResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/estacoes/saude")
@Tag(name = "Saúde das estações", description = "Último batimento de cada estação da portaria")
public class SaudeEstacoesController {

    private final ConsultarSaudeEstacoesUseCase consultarSaudeEstacoesUseCase;
    private final AvisoMemoriaBanco avisoMemoriaBanco;

    @Operation(summary = "Situação de cada estação: Core, TopData, catracas, sincronismo, relógio e pendências")
    @GetMapping
    public ResponseEntity<SaudeEstacoesResponse> listar() {
        return ResponseEntity.ok(SaudeEstacoesResponse.from(consultarSaudeEstacoesUseCase.execute(),
                AvaliacaoSaude.SEM_SINAL.toSeconds(), avisoMemoriaBanco.aviso().orElse(null)));
    }
}
