package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.gateway.EstacaoCadastroGateway;
import java.time.LocalDateTime;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import br.com.startjob.acesso.core.domain.estacao.EstacaoCadastro;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.usecase.estacao.EstacoesUseCase;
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

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/estacoes")
@Tag(name = "Estações", description = "Contas de máquina das estações e a configuração que cada uma baixa")
public class EstacaoController {

    private final EstacoesUseCase useCase;
    private final ObjectMapper objectMapper;

    /** {@code senha} e {@code senhaHikivision} vazias mantêm as atuais. */
    public record SalvarEstacaoRequest(Long id, String nome, String login, Status status, String senha,
                                       Boolean principalDaUnidade, String principalMode, String topdataUrl,
                                       String hikivisionBaseUrl, String hikivisionUsername,
                                       String senhaHikivision) {
    }

    @Operation(summary = "Estações ativas, com a principal da unidade e o último batimento de cada uma")
    @GetMapping
    public ResponseEntity<List<EstacaoCadastro>> listar(@RequestParam(required = false) String busca) {
        return ResponseEntity.ok(useCase.listar(busca));
    }

    @Operation(summary = "Cria ou altera a conta de máquina e a configuração da estação")
    @PostMapping
    public ResponseEntity<EstacaoCadastro> salvar(@RequestBody SalvarEstacaoRequest r) {
        return ResponseEntity.ok(useCase.salvar(new EstacaoCadastro(r.id(), r.nome(), r.login(), r.status(),
                Boolean.TRUE.equals(r.principalDaUnidade()), r.principalMode(), r.topdataUrl(), r.hikivisionBaseUrl(),
                r.hikivisionUsername(), false, null, null), r.senha(), r.senhaHikivision()));
    }

    /** {@code equipamentos} é a lista que o Core enviou (sem senhas); vazia se a estação ainda não enviou backup. */
    public record BackupEquipamentosResponse(String estacao, LocalDateTime gravadoEm, int quantidade,
                                             JsonNode equipamentos) {
    }

    @Operation(summary = "Backup dos equipamentos (catracas e configurações do TopData) enviado pela estação")
    @GetMapping("/{id}/backup-equipamentos")
    public ResponseEntity<BackupEquipamentosResponse> backupEquipamentos(@PathVariable Long id) {
        EstacaoCadastroGateway.BackupEquipamentos b = useCase.backupEquipamentos(id);
        JsonNode lista = lista(b.json());
        boolean vazio = lista.isEmpty();
        return ResponseEntity.ok(new BackupEquipamentosResponse(b.nomeEstacao(), vazio ? null : b.gravadoEm(),
                lista.size(), lista));
    }

    private JsonNode lista(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.createArrayNode();
        }
        try {
            JsonNode n = objectMapper.readTree(json);
            return n != null && n.isArray() ? n : objectMapper.createArrayNode();
        } catch (RuntimeException e) {
            return objectMapper.createArrayNode();
        }
    }

    @Operation(summary = "Exclui (logicamente) a estação")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        useCase.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
