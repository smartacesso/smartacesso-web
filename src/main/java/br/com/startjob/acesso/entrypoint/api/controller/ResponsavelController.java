package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.responsavel.ResponsavelCadastro;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.usecase.responsavel.ResponsaveisUseCase;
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

import java.time.LocalDate;
import java.util.List;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/responsaveis")
@Tag(name = "Responsáveis", description = "Responsáveis pelos dependentes, com login no app")
public class ResponsavelController {

    private final ResponsaveisUseCase useCase;

    /** {@code senha} vazia mantém a atual. */
    public record SalvarResponsavelRequest(Long id, String nome, String email, String cpf, String rg, String celular,
                                           LocalDate dataNascimento, String descricao, Status status, String login,
                                           String senha) {
    }

    @Operation(summary = "Responsáveis ativos, por nome, login ou CPF, com quantos dependentes cada um tem")
    @GetMapping
    public ResponseEntity<List<ResponsavelCadastro>> listar(@RequestParam(required = false) String busca) {
        return ResponseEntity.ok(useCase.listar(busca));
    }

    @Operation(summary = "Um responsável")
    @GetMapping("/{id}")
    public ResponseEntity<ResponsavelCadastro> buscar(@PathVariable Long id) {
        return ResponseEntity.ok(useCase.buscar(id));
    }

    @Operation(summary = "Cria ou altera um responsável e o usuário web do mesmo login")
    @PostMapping
    public ResponseEntity<ResponsavelCadastro> salvar(@RequestBody SalvarResponsavelRequest r) {
        return ResponseEntity.ok(useCase.salvar(new ResponsavelCadastro(r.id(), r.nome(), r.email(), r.cpf(), r.rg(),
                r.celular(), r.dataNascimento(), r.descricao(), r.status(), r.login(), false, 0), r.senha()));
    }

    @Operation(summary = "Exclui (logicamente) um responsável e inativa o usuário web dele")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        useCase.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
