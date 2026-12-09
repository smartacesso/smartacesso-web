package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.usecase.senha.RedefinirSenhaUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/public/senha")
@Tag(name = "Esqueci minha senha (público)", description = "Pedido de link por e-mail e troca da senha do painel")
public class RedefinicaoSenhaPublicController {

    private final RedefinirSenhaUseCase useCase;

    public record PedidoRequest(String email) {
    }

    public record LinkRequest(Long id, String token) {
    }

    public record TrocaRequest(Long id, String token, String senha, String confirmacao) {
    }

    @Operation(summary = "Envia o link de troca de senha ao e-mail, se ele estiver cadastrado")
    @PostMapping("/esqueci")
    public ResponseEntity<Map<String, String>> esqueci(@RequestBody PedidoRequest r) {
        return ResponseEntity.ok(Map.of("message", useCase.solicitar(r == null ? null : r.email())));
    }

    @Operation(summary = "Confere se o link ainda vale")
    @PostMapping("/link")
    public ResponseEntity<Map<String, Boolean>> link(@RequestBody LinkRequest r) {
        useCase.conferir(r == null ? null : r.id(), r == null ? null : r.token());
        return ResponseEntity.ok(Map.of("valido", true));
    }

    @Operation(summary = "Define a nova senha com o token do link")
    @PostMapping("/redefinir")
    public ResponseEntity<Map<String, String>> redefinir(@RequestBody TrocaRequest r) {
        useCase.redefinir(r.id(), r.token(), r.senha(), r.confirmacao());
        return ResponseEntity.ok(Map.of("message", "Senha alterada. Entre com a nova senha."));
    }
}
