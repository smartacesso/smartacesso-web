package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.usecase.alteracaoemmassa.AlterarDadosEmMassaUseCase;
import br.com.startjob.acesso.core.usecase.alteracaoemmassa.ConsultaPedestresAlteracaoEmMassaUseCase;
import br.com.startjob.acesso.core.usecase.alteracaoemmassa.SalvarJustificativaEmMassaUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.AlterarDadosEmMassaRequest;
import br.com.startjob.acesso.entrypoint.api.dto.PageResponse;
import br.com.startjob.acesso.entrypoint.api.dto.PedestreResumoResponse;
import br.com.startjob.acesso.entrypoint.api.dto.ResultadoAlteracaoEmMassaResponse;
import br.com.startjob.acesso.entrypoint.api.dto.ResultadoJustificativaEmMassaResponse;
import br.com.startjob.acesso.entrypoint.api.dto.SalvarJustificativaEmMassaRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/alteracoes-em-massa")
@Tag(name = "Alteração em Massa Controller", description = "Endpoints para consulta e alteração em massa de dados, regras e justificativas de pedestres")
public class AlteracaoEmMassaController {

    private final ConsultaPedestresAlteracaoEmMassaUseCase consultaPedestresAlteracaoEmMassaUseCase;
    private final AlterarDadosEmMassaUseCase alterarDadosEmMassaUseCase;
    private final SalvarJustificativaEmMassaUseCase salvarJustificativaEmMassaUseCase;

    @Operation(summary = "Lista pedestres elegíveis para alteração em massa de forma paginada com filtros organizacionais e nome da regra ativa")
    @GetMapping("/pedestres")
    public ResponseEntity<PageResponse<PedestreResumoResponse>> buscarPedestres(
            @RequestParam(required = false) String matricula,
            @RequestParam(required = false) String codigoCartaoAcesso,
            @RequestParam(required = false) String nome,
            @RequestParam(required = false) String cpf,
            @RequestParam(required = false) Long idEmpresa,
            @RequestParam(required = false) Long idDepartamento,
            @RequestParam(required = false) Long idCentroCusto,
            @RequestParam(required = false) Long idCargo,
            @RequestParam(required = false) Status status,
            Pageable pageable) {

        PedestreFiltro filtro = PedestreFiltro.builder()
                .matricula(matricula)
                .codigoCartaoAcesso(codigoCartaoAcesso)
                .nome(nome)
                .cpf(cpf)
                .tipo(TipoPedestre.PEDESTRE)
                .idEmpresa(idEmpresa)
                .idDepartamento(idDepartamento)
                .idCentroCusto(idCentroCusto)
                .idCargo(idCargo)
                .status(status)
                .build();

        log.info("Buscando pedestres para alteração em massa. Filtros - nome: {}, idEmpresa: {}, idDepartamento: {}, idCentroCusto: {}, idCargo: {}",
                nome, idEmpresa, idDepartamento, idCentroCusto, idCargo);

        PageResponse<PedestreResumoResponse> page = PageResponse.from(
                consultaPedestresAlteracaoEmMassaUseCase.execute(filtro, pageable)
                        .map(PedestreResumoResponse::fromDomain));

        return ResponseEntity.ok(page);
    }

    @Operation(summary = "Executa alteração em massa de dados organizacionais, sempre liberado e/ou regra de acesso para os pedestres selecionados")
    @PostMapping("/dados")
    public ResponseEntity<ResultadoAlteracaoEmMassaResponse> alterarDadosEmMassa(
            @Valid @RequestBody AlterarDadosEmMassaRequest request) {

        log.info("Executando alteração em massa de dados. selecionarTodosFiltrados={}, qtdIds={}, idEmpresa={}, sempreLiberado={}, idRegra={}",
                request.selecionarTodosFiltrados(),
                request.idsPedestres() != null ? request.idsPedestres().size() : 0,
                request.idEmpresa(),
                request.sempreLiberado(),
                request.regra() != null ? request.regra().idRegra() : null);

        var resultado = alterarDadosEmMassaUseCase.execute(request.toDomain());

        return ResponseEntity.ok(ResultadoAlteracaoEmMassaResponse.fromDomain(resultado));
    }

    @Operation(summary = "Define período de agendamento de liberação e justificativa em massa para os pedestres selecionados")
    @PostMapping("/justificativas")
    public ResponseEntity<ResultadoJustificativaEmMassaResponse> salvarJustificativaEmMassa(
            @Valid @RequestBody SalvarJustificativaEmMassaRequest request) {

        log.info("Salvando justificativa/agendamento em massa. selecionarTodosFiltrados={}, qtdIds={}, inicio={}, fim={}",
                request.selecionarTodosFiltrados(),
                request.idsPedestres() != null ? request.idsPedestres().size() : 0,
                request.dataInicio(),
                request.dataFim());

        var resultado = salvarJustificativaEmMassaUseCase.execute(request.toDomain());

        return ResponseEntity.ok(ResultadoJustificativaEmMassaResponse.fromDomain(resultado));
    }
}
