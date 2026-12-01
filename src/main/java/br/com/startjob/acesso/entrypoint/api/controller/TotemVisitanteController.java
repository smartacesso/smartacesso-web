package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.usecase.totem.CadastrarVisitanteTotemUseCase;
import br.com.startjob.acesso.core.usecase.totem.ListarEmpresasTotemUseCase;
import br.com.startjob.acesso.core.usecase.totem.VerificarCpfTotemUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.CadastrarVisitanteTotemRequest;
import br.com.startjob.acesso.entrypoint.api.dto.EmpresaTotemResponse;
import br.com.startjob.acesso.entrypoint.api.dto.ResultadoCadastroTotemResponse;
import br.com.startjob.acesso.entrypoint.api.dto.VerificacaoCpfTotemResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/totem-visitantes")
@Tag(name = "Totem de Visitantes Controller", description = "Endpoints para autoatendimento de visitantes no totem")
public class TotemVisitanteController {

    private final ListarEmpresasTotemUseCase listarEmpresasTotemUseCase;
    private final VerificarCpfTotemUseCase verificarCpfTotemUseCase;
    private final CadastrarVisitanteTotemUseCase cadastrarVisitanteTotemUseCase;

    @Operation(summary = "Lista empresas disponíveis para seleção no totem de visitantes")
    @GetMapping("/empresas")
    public ResponseEntity<List<EmpresaTotemResponse>> listarEmpresas() {
        log.info("Listando empresas para o totem de visitantes");

        List<EmpresaTotemResponse> empresas = listarEmpresasTotemUseCase.execute().stream()
                .map(EmpresaTotemResponse::fromDomain)
                .toList();

        return ResponseEntity.ok(empresas);
    }

    @Operation(summary = "Verifica se um CPF já está cadastrado e retorna dados de pré-preenchimento para visitantes")
    @GetMapping("/verificar-cpf")
    public ResponseEntity<VerificacaoCpfTotemResponse> verificarCpf(@RequestParam String cpf) {
        log.info("Verificando CPF no totem de visitantes");

        var verificacao = verificarCpfTotemUseCase.execute(cpf);

        return ResponseEntity.ok(VerificacaoCpfTotemResponse.fromDomain(verificacao));
    }

    @Operation(summary = "Realiza o cadastro de visitante pelo totem (liberação automática ou solicitação de aprovação)")
    @PostMapping
    public ResponseEntity<ResultadoCadastroTotemResponse> cadastrarVisitante(
            @Valid @RequestBody CadastrarVisitanteTotemRequest request) {
        log.info("Recebendo cadastro de visitante no totem - idEmpresa: {}, nome: {}",
                request.idEmpresa(), request.nome());

        var resultado = cadastrarVisitanteTotemUseCase.execute(request.toDomain());

        return ResponseEntity.ok(ResultadoCadastroTotemResponse.fromDomain(resultado));
    }
}
