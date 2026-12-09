package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.alerta.Alerta;
import br.com.startjob.acesso.core.usecase.alerta.ConsultarAlertasUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/alertas")
@Tag(name = "Alertas", description = "O que precisa de atenção, com a tela que resolve")
public class AlertaController {

    private final ConsultarAlertasUseCase useCase;

    @Operation(summary = "Alertas do cliente, os de severidade ALTA primeiro")
    @GetMapping
    public ResponseEntity<List<Alerta>> listar() {
        return ResponseEntity.ok(useCase.listar());
    }
}
