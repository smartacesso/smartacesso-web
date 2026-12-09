package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.rhid.ConfigRhid;
import br.com.startjob.acesso.core.domain.rhid.ResultadoAfdRhid;
import br.com.startjob.acesso.core.domain.rhid.ResultadoExportacaoRhid;
import br.com.startjob.acesso.core.usecase.rhid.ConfiguracaoRhidUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Configuração e execução manual da integração RHID/TOTVS (tela rhidConfig do legado). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/rhid")
@Tag(name = "Integração RHID", description = "Configuração RHID/TOTVS, importação de funcionários e AFD")
public class RhidController {

    private final ConfiguracaoRhidUseCase useCase;

    /** modo: COMPLETA, INCREMENTAL ou PARCIAL (com {@code desde}). */
    public record ImportarRequest(String modo, LocalDate desde) {
    }

    public record AfdRequest(LocalDate inicio, LocalDate fim) {
    }

    @GetMapping
    public ResponseEntity<List<ConfigRhid>> listar() {
        return ResponseEntity.ok(useCase.listar());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ConfigRhid> obter(@PathVariable Long id) {
        return ResponseEntity.ok(useCase.obter(id));
    }

    @Operation(summary = "Cria a configuração do cliente (uma por cliente); senhas vazias na edição mantêm as gravadas")
    @PostMapping
    public ResponseEntity<ConfigRhid> criar(@RequestBody ConfigRhid c) {
        c.setId(null);
        return ResponseEntity.ok(useCase.salvar(c));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ConfigRhid> alterar(@PathVariable Long id, @RequestBody ConfigRhid c) {
        c.setId(id);
        return ResponseEntity.ok(useCase.salvar(c));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        useCase.excluir(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Importa os funcionários da fonte (TOTVS) e exporta ao RHID agora",
            description = "Pode demorar vários minutos (o RHID limita o ritmo das chamadas).")
    @PostMapping("/{id}/importar")
    public ResponseEntity<ResultadoExportacaoRhid> importar(@PathVariable Long id, @RequestBody ImportarRequest r) {
        return ResponseEntity.ok(useCase.importar(id, r.modo(), r.desde()));
    }

    @Operation(summary = "Baixa o AFD do período de cada domínio e grava no caminho configurado")
    @PostMapping("/{id}/afd")
    public ResponseEntity<ResultadoAfdRhid> afd(@PathVariable Long id, @RequestBody AfdRequest r) {
        return ResponseEntity.ok(useCase.exportarAfd(id, r.inicio(), r.fim()));
    }
}
