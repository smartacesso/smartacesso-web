package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.equipamento.SituacaoEquipamentos;
import br.com.startjob.acesso.core.usecase.equipamento.SituacaoEquipamentosUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/equipamentos/situacao")
@Tag(name = "Equipamentos", description = "Situação das catracas e câmeras, só para consulta")
public class EquipamentoSituacaoController {

    private final SituacaoEquipamentosUseCase useCase;

    @Operation(summary = "Catracas e câmeras: estado, último giro e sem giro há 1 hora")
    @GetMapping
    public ResponseEntity<SituacaoEquipamentos> situacao() {
        return ResponseEntity.ok(useCase.execute());
    }
}
