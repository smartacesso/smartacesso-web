package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.convite.Convite;
import br.com.startjob.acesso.core.usecase.convite.ConviteVisitanteUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/convites")
@Tag(name = "Convites", description = "Convite de visitante com período, QR ou link de cadastro facial")
public class ConviteController {

    private final ConviteVisitanteUseCase useCase;

    /** {@code modo}: QR (padrão) ou FACE. */
    public record CriarConviteRequest(String nome, String documento, Long idEmpresa, LocalDateTime inicio,
                                      LocalDateTime fim, String modo) {
    }

    @Operation(summary = "Convites vigentes (fim do período a partir de agora), do que vence antes")
    @GetMapping
    public ResponseEntity<List<Convite>> vigentes() {
        return ResponseEntity.ok(useCase.vigentes());
    }

    @Operation(summary = "Cria o convite e devolve o QR de acesso ou o link do pré-cadastro facial")
    @PostMapping
    public ResponseEntity<Convite> criar(@RequestBody CriarConviteRequest r) {
        return ResponseEntity.ok(useCase.criar(r.nome(), r.documento(), r.idEmpresa(), r.inicio(), r.fim(), r.modo()));
    }
}
