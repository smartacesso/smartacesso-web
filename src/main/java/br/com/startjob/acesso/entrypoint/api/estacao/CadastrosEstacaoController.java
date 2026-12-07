package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.administracao.CadastrosEstacaoUseCase;
import br.com.startjob.acesso.entrypoint.api.estacao.AdministracaoEstacaoController.NomeItem;
import br.com.startjob.acesso.entrypoint.api.estacao.AdministracaoEstacaoController.UsuarioItem;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Empresas, componentes da empresa e responsáveis pelo desktop da portaria (DesktopParidadeApi do legado), no
 * mesmo JSON: NomeItem (extra = CNPJ), ComponentesItem e UsuarioItem sem senha.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: cadastros", description = "Empresas, componentes e responsáveis pelo desktop")
public class CadastrosEstacaoController {

    private final CadastrosEstacaoUseCase useCase;

    public record ComponentesItem(List<NomeItem> departamentos, List<NomeItem> centros, List<NomeItem> cargos) {
    }

    public record ComponenteRequest(String tipo, String nome) {
    }

    @GetMapping("/empresas")
    public ResponseEntity<?> empresas(@RequestParam(value = "client", required = false) Long client,
                                      @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> useCase.empresas(estacao.clienteId()).stream()
                .map(e -> new NomeItem(e.getId(), e.getNome(), e.getCnpj(),
                        e.getStatus() == null ? null : e.getStatus().name()))
                .toList());
    }

    @Operation(summary = "Cria ou edita empresa (nome, CNPJ em extra, status)")
    @PostMapping("/empresas")
    public ResponseEntity<?> salvarEmpresa(@RequestBody(required = false) NomeItem b,
                                           @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null) {
            return erro("Nome é obrigatório.");
        }
        return gravar(() -> useCase.salvarEmpresa(estacao.clienteId(), b.id(), b.nome(), b.extra(), b.status()));
    }

    @GetMapping("/empresas/{id}/componentes")
    public ResponseEntity<?> componentes(@PathVariable Long id, @AuthenticationPrincipal StationPrincipal estacao) {
        return executar(() -> {
            CadastrosEstacaoUseCase.Componentes c = useCase.componentes(estacao.clienteId(), id);
            return new ComponentesItem(
                    c.departamentos().stream().map(d -> new NomeItem(d.getId(), d.getNome(), null, null)).toList(),
                    c.centros().stream().map(d -> new NomeItem(d.getId(), d.getNome(), null, null)).toList(),
                    c.cargos().stream().map(d -> new NomeItem(d.getId(), d.getNome(), null, null)).toList());
        });
    }

    @Operation(summary = "Acrescenta departamento (DEPARTAMENTO), centro de custo (CENTRO) ou cargo (CARGO)")
    @PostMapping("/empresas/{id}/componentes")
    public ResponseEntity<?> salvarComponente(@PathVariable Long id, @RequestBody(required = false) ComponenteRequest b,
                                              @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null) {
            return erro("Informe o tipo e o nome.");
        }
        return gravar(() -> useCase.adicionarComponente(estacao.clienteId(), id, b.tipo(), b.nome()));
    }

    @GetMapping("/responsaveis")
    public ResponseEntity<?> responsaveis(@RequestParam(value = "client", required = false) Long client,
                                          @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> useCase.responsaveis(estacao.clienteId()).stream()
                .map(r -> new UsuarioItem(r.id(), r.nome(), r.login(), null, null,
                        r.status() == null ? null : r.status().name(), null))
                .toList());
    }

    @Operation(summary = "Cria ou edita responsável (nome, login, status e senha de pelo menos 6 caracteres)")
    @PostMapping("/responsaveis")
    public ResponseEntity<?> salvarResponsavel(@RequestBody(required = false) UsuarioItem b,
                                               @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null) {
            return erro("Nome é obrigatório.");
        }
        return gravar(() -> useCase.salvarResponsavel(estacao.clienteId(), b.id(), b.nome(), b.login(), b.status(),
                b.senha()), "Responsável salvo.");
    }

    private static ResponseEntity<?> executar(Supplier<Object> acao) {
        try {
            return ResponseEntity.ok(acao.get());
        } catch (BusinessException e) {
            return erro(e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro nos cadastros pela estação", e);
            return erro("Não foi possível concluir a operação.");
        }
    }

    private static ResponseEntity<?> gravar(Runnable acao) {
        return gravar(acao, "Registro salvo.");
    }

    private static ResponseEntity<?> gravar(Runnable acao, String mensagem) {
        return executar(() -> {
            acao.run();
            return Map.of("status", "OK", "message", mensagem);
        });
    }

    private static ResponseEntity<Map<String, String>> erro(String mensagem) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", mensagem));
    }
}
