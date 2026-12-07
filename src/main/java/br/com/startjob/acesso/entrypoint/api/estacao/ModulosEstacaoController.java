package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.regra.Horario;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.totem.CadastroTotemInput;
import br.com.startjob.acesso.core.domain.totem.ResultadoCadastroTotem;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusResultadoTotem;
import br.com.startjob.acesso.core.enumeration.TipoEscala;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.regra.RegraEstacaoUseCase;
import br.com.startjob.acesso.core.usecase.totem.TotemEstacaoUseCase;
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
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Totem e regras operados pelo desktop da portaria (DesktopModulosApi do legado), com o cliente do JWT de
 * estação. Erros 400/404 com {"message"}, como no legado.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: totem e regras", description = "Aprovações do totem, autoatendimento e regras")
public class ModulosEstacaoController {

    private final TotemEstacaoUseCase totem;
    private final RegraEstacaoUseCase regras;

    public record TotemPendenteItem(Long id, String cpf, String nome, String empresa, Long empresaId,
                                    String observacao, String fotoBase64) {
        static TotemPendenteItem de(CadastroExterno s) {
            Empresa e = s.getEmpresa();
            byte[] foto = s.getPrimeiraFoto();
            return new TotemPendenteItem(s.getId(), s.getCpfVisitante(), s.getNomeVisitante(),
                    e == null ? null : e.getNome(), e == null ? null : e.getId(), s.getObservacaoTotem(),
                    foto == null || foto.length == 0 ? null : Base64.getEncoder().encodeToString(foto));
        }
    }

    public record AcaoItem(String status, String mensagem) {
    }

    public record MotivoRequest(String motivo) {
    }

    public record TotemAutoRequest(String cpf, String nome, Long empresaId, String observacao, String fotoBase64) {
    }

    public record HorarioRequest(Long id, String nome, String status, String diasSemana, String horarioInicio,
                                 String horarioFim, Long qtdeDeCreditos, String uniqueId) {
    }

    public record SaveRegraRequest(Long id, String nome, String status, String tipo, String tipoPedestre,
                                   Long idEmpresa, String descricao, String validade, String dataInicioPeriodo,
                                   String dataFimPeriodo, String tipoEscala, String horarioInicioTurno,
                                   Long qtdeDeCreditos, Long diasValidadeCredito, List<HorarioRequest> horarios,
                                   String uniqueId) {
    }

    @Operation(summary = "Solicitações do totem aguardando aprovação, com foto")
    @GetMapping("/totem/pendentes")
    public ResponseEntity<?> pendentes(@RequestParam(value = "client", required = false) Long client,
                                       @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro(HttpStatus.BAD_REQUEST, "Cliente é obrigatório.");
        }
        return executar(() -> totem.pendentes(estacao.clienteId()).stream().map(TotemPendenteItem::de).toList());
    }

    @GetMapping("/totem/pendentes/count")
    public ResponseEntity<?> contar(@RequestParam(value = "client", required = false) Long client,
                                    @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro(HttpStatus.BAD_REQUEST, "Cliente é obrigatório.");
        }
        return executar(() -> Map.of("total", totem.contarPendentes(estacao.clienteId())));
    }

    @Operation(summary = "Aprova a solicitação: grava o visitante e manda a face (APROVADO ou PENDENTE_FACIAL)")
    @PostMapping("/totem/{id}/aprovar")
    public ResponseEntity<?> aprovar(@PathVariable Long id, @RequestParam(value = "user", required = false) Long user,
                                     @AuthenticationPrincipal StationPrincipal estacao) {
        return executar(() -> decisao(totem.aprovar(estacao.clienteId(), id, user)));
    }

    @PostMapping("/totem/{id}/recusar")
    public ResponseEntity<?> recusar(@PathVariable Long id, @RequestBody(required = false) MotivoRequest body,
                                     @AuthenticationPrincipal StationPrincipal estacao) {
        return executar(() -> decisao(totem.recusar(estacao.clienteId(), id, body == null ? null : body.motivo())));
    }

    @Operation(summary = "Autoatendimento do totem: LIBERADO na hora ou AGUARDANDO_APROVACAO da empresa")
    @PostMapping("/totem/autoatendimento")
    public ResponseEntity<?> autoatendimento(@RequestParam(value = "user", required = false) Long user,
                                             @RequestBody(required = false) TotemAutoRequest body,
                                             @AuthenticationPrincipal StationPrincipal estacao) {
        if (body == null) {
            return erro(HttpStatus.BAD_REQUEST, "Cliente e dados do visitante são obrigatórios.");
        }
        return executar(() -> {
            CadastroTotemInput input = new CadastroTotemInput();
            input.setCpf(body.cpf());
            input.setNome(body.nome());
            input.setIdEmpresa(body.empresaId());
            input.setObservacoes(body.observacao());
            input.setFoto(base64(body.fotoBase64()));
            ResultadoCadastroTotem r = totem.autoatendimento(estacao.clienteId(), user, input);
            return StatusResultadoTotem.AGUARDANDO_APROVACAO.equals(r.getStatus())
                    ? new AcaoItem("AGUARDANDO_APROVACAO", r.getMensagem())
                    : new AcaoItem("LIBERADO", "Cadastro concluído com sucesso.");
        });
    }

    @Operation(summary = "Regra do cliente pelo unique id ou id, no formato do sincronismo (RegraTO)")
    @GetMapping("/requestRegra")
    public ResponseEntity<?> requestRegra(@RequestParam(value = "client", required = false) Long client,
                                          @RequestParam(value = "id", required = false) Long id,
                                          @RequestParam(value = "uniqueId", required = false) String uniqueId,
                                          @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null || (id == null && (uniqueId == null || uniqueId.isBlank()))) {
            return erro(HttpStatus.BAD_REQUEST, "Cliente e id ou uniqueId são obrigatórios.");
        }
        return regras.buscar(estacao.clienteId(), id, uniqueId)
                .<ResponseEntity<?>>map(r -> ResponseEntity.ok(SincronismoDtos.RegraTO.de(r)))
                .orElseGet(() -> erro(HttpStatus.NOT_FOUND, "Regra não encontrada."));
    }

    @Operation(summary = "Cria ou edita regra com as validações da tela web; as estações sincronizam na hora")
    @PostMapping("/saveRegra")
    public ResponseEntity<?> saveRegra(@RequestParam(value = "client", required = false) Long client,
                                       @RequestBody(required = false) SaveRegraRequest body,
                                       @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null || body == null) {
            return erro(HttpStatus.BAD_REQUEST, "Cliente e dados da regra são obrigatórios.");
        }
        return executar(() -> SincronismoDtos.RegraTO.de(regras.salvar(estacao.clienteId(), paraRegra(body),
                body.uniqueId())));
    }

    @PostMapping("/removeRegra")
    public ResponseEntity<?> removeRegra(@RequestParam(value = "client", required = false) Long client,
                                         @RequestParam(value = "id", required = false) Long id,
                                         @RequestParam(value = "uniqueId", required = false) String uniqueId,
                                         @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null || (id == null && (uniqueId == null || uniqueId.isBlank()))) {
            return erro(HttpStatus.BAD_REQUEST, "Cliente e id ou uniqueId são obrigatórios.");
        }
        try {
            regras.remover(estacao.clienteId(), id, uniqueId);
            return ResponseEntity.noContent().build();
        } catch (RegraEstacaoUseCase.NaoEncontrada e) {
            return erro(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    /** Status, tipo e tipo de pedestre inválidos dão a mensagem do legado; o resto valida o SalvarRegraUseCase. */
    static Regra paraRegra(SaveRegraRequest b) {
        if (b.nome() == null || b.nome().isBlank()) {
            throw new BusinessException("Nome é obrigatório.");
        }
        if (b.status() == null || b.tipo() == null || b.tipoPedestre() == null) {
            throw new BusinessException("Status, tipo e tipo de pedestre são obrigatórios.");
        }
        Regra r = new Regra();
        try {
            r.setStatus(Status.valueOf(b.status()));
            r.setTipo(TipoRegra.valueOf(b.tipo()));
            r.setTipoPedestre(TipoPedestre.valueOf(b.tipoPedestre()));
            r.setTipoEscala(b.tipoEscala() == null || b.tipoEscala().isBlank() ? null : TipoEscala.valueOf(b.tipoEscala()));
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Tipo, status ou tipo de pedestre inválido.");
        }
        r.setId(b.id());
        r.setNome(b.nome().trim());
        r.setDescricao(b.descricao() == null ? null : b.descricao().trim());
        r.setValidade(dia(b.validade()));
        if (b.idEmpresa() != null) {
            Empresa e = new Empresa();
            e.setId(b.idEmpresa());
            r.setEmpresa(e);
        }
        r.setDataInicioPeriodo(dia(b.dataInicioPeriodo()));
        r.setDataFimPeriodo(dia(b.dataFimPeriodo()));
        r.setHorarioInicioTurno(hora(b.horarioInicioTurno()));
        r.setQtdeDeCreditos(b.qtdeDeCreditos());
        r.setDiasValidadeCredito(b.diasValidadeCredito());
        List<Horario> horarios = new ArrayList<>();
        if (b.horarios() != null) {
            for (HorarioRequest h : b.horarios()) {
                Horario novo = new Horario();
                novo.setId(h.id());
                novo.setNome(h.nome() == null ? null : h.nome().trim());
                try {
                    novo.setStatus(h.status() == null || h.status().isBlank() ? null : Status.valueOf(h.status()));
                } catch (IllegalArgumentException e) {
                    throw new BusinessException("Status do horário é obrigatório.");
                }
                novo.setDiasSemana(h.diasSemana() == null ? null : h.diasSemana().trim());
                novo.setHorarioInicio(hora(h.horarioInicio()));
                novo.setHorarioFim(hora(h.horarioFim()));
                novo.setQtdeDeCreditos(h.qtdeDeCreditos());
                novo.setUniqueId(uuid(h.uniqueId()));
                horarios.add(novo);
            }
        }
        r.setHorarios(horarios);
        return r;
    }

    private static AcaoItem decisao(ResultadoDecisaoTotem r) {
        return new AcaoItem(r.getStatus() == null ? null : r.getStatus().name(), r.getMensagem());
    }

    private static ResponseEntity<?> executar(Supplier<Object> acao) {
        try {
            return ResponseEntity.ok(acao.get());
        } catch (RegraEstacaoUseCase.NaoEncontrada e) {
            return erro(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (BusinessException e) {
            return erro(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro nos módulos da estação", e);
            return erro(HttpStatus.BAD_REQUEST, "Não foi possível concluir a operação.");
        }
    }

    private static ResponseEntity<Map<String, String>> erro(HttpStatus status, String mensagem) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(Map.of("message", mensagem));
    }

    private static LocalDate dia(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        return LocalDate.parse(v.length() >= 10 ? v.substring(0, 10) : v);
    }

    /** "HH:mm" ou data e hora (HH:mm nas posições 11 a 16), no dia de hoje, como o parseTime do legado. */
    static LocalDateTime hora(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        String hhmm = v.length() > 5 ? v.substring(11, 16) : v.substring(0, 5);
        return LocalDate.now().atTime(LocalTime.parse(hhmm));
    }

    private static UUID uuid(String v) {
        try {
            return v == null || v.isBlank() ? null : UUID.fromString(v.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static byte[] base64(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        String s = v.startsWith("data:") && v.contains(",") ? v.substring(v.indexOf(',') + 1) : v;
        return Base64.getMimeDecoder().decode(s.trim());
    }
}
