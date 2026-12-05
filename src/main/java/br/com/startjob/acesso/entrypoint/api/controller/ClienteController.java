package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.cliente.ClienteAdmin;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.usecase.cliente.GestaoClientesUseCase;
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

/** Gestão de clientes da plataforma (só unidade mestre, como o legado). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/clientes")
@Tag(name = "Clientes", description = "Gestão das unidades da plataforma")
public class ClienteController {

    private final GestaoClientesUseCase useCase;

    /** {@code loginAdministrador} e {@code senhaAdministrador}: obrigatórios ao criar; ao editar, trocam o acesso. */
    public record SalvarClienteRequest(Long id, String nome, String unidade, String cnpj, String email, String telefone,
                                       String celular, String contato, Status status, List<ClienteAdmin.Plano> planos,
                                       String loginAdministrador, String senhaAdministrador) {
    }

    @Operation(summary = "Clientes ativos da plataforma, por nome ou unidade")
    @GetMapping
    public ResponseEntity<List<ClienteAdmin>> listar(@RequestParam(required = false) String busca) {
        return ResponseEntity.ok(useCase.listar(busca));
    }

    @Operation(summary = "Um cliente, com os planos")
    @GetMapping("/{id}")
    public ResponseEntity<ClienteAdmin> buscar(@PathVariable Long id) {
        return ResponseEntity.ok(useCase.buscar(id));
    }

    @Operation(summary = "Cria ou altera um cliente, os planos e o administrador da unidade")
    @PostMapping
    public ResponseEntity<ClienteAdmin> salvar(@RequestBody SalvarClienteRequest r) {
        return ResponseEntity.ok(useCase.salvar(new ClienteAdmin(r.id(), r.nome(), r.unidade(), r.cnpj(), r.email(),
                r.telefone(), r.celular(), r.contato(), r.status(), r.planos() == null ? List.of() : r.planos(),
                null, 0), r.loginAdministrador(), r.senhaAdministrador()));
    }

    @Operation(summary = "Exclui (logicamente) um cliente")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        useCase.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
