package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.AlterarDadosEmMassaInput;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.RegraAlteracaoEmMassaInput;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.SalvarJustificativaEmMassaInput;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AlteracaoEmMassaGateway;
import br.com.startjob.acesso.core.usecase.alteracaoemmassa.AlterarDadosEmMassaUseCase;
import br.com.startjob.acesso.core.usecase.alteracaoemmassa.SalvarJustificativaEmMassaUseCase;
import br.com.startjob.acesso.core.usecase.cadastroerro.CadastrosComErroUseCase;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Alteração em massa e cadastros com erro pelo desktop da portaria (DesktopParidadeApi do legado), com o
 * cliente do JWT de estação, sobre os casos de uso das telas web.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: manutenção", description = "Alteração em massa e cadastros com erro pelo desktop")
public class ManutencaoEstacaoController {

    static final int LIMITE_LISTA = 4000;

    private final AlteracaoEmMassaGateway alteracaoEmMassaGateway;
    private final AlterarDadosEmMassaUseCase alterarDados;
    private final SalvarJustificativaEmMassaUseCase justificativa;
    private final CadastrosComErroUseCase cadastrosComErro;
    private final DesktopSyncGateway desktopSyncGateway;

    public record PedestreMassaItem(Long id, String nome, String empresa, Boolean sempreLiberado) {
    }

    public record AlteracaoMassaRequest(List<Long> ids, Long empresaId, Long departamentoId, Long centroId,
                                        Long cargoId, Long regraId, String validade, Long qtdeCreditos,
                                        Long diasValidadeCredito, String dataInicioPeriodo, String dataFimPeriodo,
                                        Boolean sempreLiberado) {
    }

    public record JustificativaRequest(List<Long> ids, String inicio, String fim, String texto) {
    }

    public record ErroItem(Long id, String nome, String cpf, String motivo, Long pedestreId, Boolean podeRefazer) {
    }

    public record RefazerItem(Long pedestreId, String tipo) {
    }

    @GetMapping("/alteracao-massa/pedestres")
    public ResponseEntity<?> pedestres(@RequestParam(value = "client", required = false) Long client,
                                       @RequestParam(value = "nome", required = false) String nome,
                                       @RequestParam(value = "empresaId", required = false) Long empresaId,
                                       @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> alteracaoEmMassaGateway.pedestresParaMassa(estacao.clienteId(), nome, empresaId,
                        LIMITE_LISTA).stream()
                .map(p -> new PedestreMassaItem(p.id(), p.nome(), p.empresa(), p.sempreLiberado())).toList());
    }

    @Operation(summary = "Aplica empresa e componentes, regra e/ou sempre liberado aos pedestres escolhidos")
    @PostMapping("/alteracao-massa")
    public ResponseEntity<?> aplicar(@RequestBody(required = false) AlteracaoMassaRequest b,
                                     @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null || b.ids() == null || b.ids().isEmpty()) {
            return erro("Selecione ao menos um pedestre.");
        }
        return executar(() -> {
            RegraAlteracaoEmMassaInput regra = b.regraId() == null ? null : RegraAlteracaoEmMassaInput.builder()
                    .idRegra(b.regraId()).validade(dia(b.validade())).qtdeDeCreditos(b.qtdeCreditos())
                    .diasValidadeCredito(b.diasValidadeCredito()).dataInicioPeriodo(dia(b.dataInicioPeriodo()))
                    .dataFimPeriodo(dia(b.dataFimPeriodo())).build();
            alterarDados.aplicarNoCliente(estacao.clienteId(), AlterarDadosEmMassaInput.builder()
                    .idsPedestres(b.ids()).idEmpresa(b.empresaId()).idDepartamento(b.departamentoId())
                    .idCentroCusto(b.centroId()).idCargo(b.cargoId()).sempreLiberado(b.sempreLiberado())
                    .regra(regra).build());
            return Map.of("status", "OK", "message", "Alteração em massa executada.");
        });
    }

    @Operation(summary = "Grava justificativa e liberação agendada para os pedestres escolhidos")
    @PostMapping("/alteracao-massa/justificativa")
    public ResponseEntity<?> justificar(@RequestBody(required = false) JustificativaRequest b,
                                        @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null || b.ids() == null || b.ids().isEmpty()) {
            return erro("Selecione ao menos um pedestre.");
        }
        return executar(() -> {
            justificativa.salvarNoCliente(estacao.clienteId(), SalvarJustificativaEmMassaInput.builder()
                    .idsPedestres(b.ids()).dataInicio(dataHora(b.inicio())).dataFim(dataHora(b.fim()))
                    .justificativa(b.texto()).build(), LocalDateTime.now());
            desktopSyncGateway.notificarSyncImediato(estacao.clienteId());
            return Map.of("status", "OK", "message", "Justificativa gravada.");
        });
    }

    @GetMapping("/cadastros-erro")
    public ResponseEntity<?> erros(@RequestParam(value = "client", required = false) Long client,
                                   @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> cadastrosComErro.listarNoCliente(estacao.clienteId()).stream()
                .map(e -> new ErroItem(e.id(), e.nome(), e.cpf(), e.motivo(), e.idPedestre(), e.podeReprocessar()))
                .toList());
    }

    @GetMapping("/cadastros-erro/count")
    public ResponseEntity<?> contarErros(@RequestParam(value = "client", required = false) Long client,
                                         @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> Map.of("total", cadastrosComErro.contarNoCliente(estacao.clienteId())));
    }

    @Operation(summary = "Manda de novo às estações os cadastros com erro do cliente")
    @PostMapping("/cadastros-erro/reprocessar")
    public ResponseEntity<?> reprocessar(@AuthenticationPrincipal StationPrincipal estacao) {
        return executar(() -> {
            CadastrosComErroUseCase.ResultadoReprocessamento r = cadastrosComErro.reprocessarNoCliente(estacao.clienteId());
            desktopSyncGateway.notificarSyncImediato(estacao.clienteId());
            return Map.of("status", "OK", "message", "Reprocessados: " + r.sucesso() + " de " + r.total() + ".");
        });
    }

    @PostMapping("/cadastros-erro/{id}/descartar")
    public ResponseEntity<?> descartar(@PathVariable Long id, @AuthenticationPrincipal StationPrincipal estacao) {
        return executar(() -> {
            cadastrosComErro.descartarNoCliente(estacao.clienteId(), id);
            return Map.of("status", "OK", "message", "Cadastro descartado.");
        });
    }

    @Operation(summary = "Qual cadastro abrir para refazer (pedestre ou visitante)")
    @GetMapping("/cadastros-erro/{id}/refazer")
    public ResponseEntity<?> refazer(@PathVariable Long id, @AuthenticationPrincipal StationPrincipal estacao) {
        return executar(() -> cadastrosComErro.listarNoCliente(estacao.clienteId()).stream()
                .filter(e -> id.equals(e.id()) && e.podeReprocessar() && e.idPedestre() != null)
                .findFirst()
                .map(e -> new RefazerItem(e.idPedestre(),
                        e.tipoPedestre() == null ? "pedestre" : e.tipoPedestre().name().toLowerCase()))
                .orElseThrow(() -> new BusinessException("Este cadastro não pode ser refeito.")));
    }

    private static LocalDate dia(String v) {
        return v == null || v.isBlank() ? null : LocalDate.parse(v.substring(0, 10));
    }

    /** "yyyy-MM-dd'T'HH:mm[:ss]", como o legado. */
    private static LocalDateTime dataHora(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        String t = v.length() == 16 ? v + ":00" : v;
        try {
            return LocalDateTime.parse(t.substring(0, 19));
        } catch (RuntimeException e) {
            throw new BusinessException("Data inválida: " + v);
        }
    }

    private static ResponseEntity<?> executar(Supplier<Object> acao) {
        try {
            return ResponseEntity.ok(acao.get());
        } catch (BusinessException e) {
            return erro(e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro na manutenção pela estação", e);
            return erro("Não foi possível concluir a operação.");
        }
    }

    private static ResponseEntity<Map<String, String>> erro(String mensagem) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", mensagem));
    }
}
