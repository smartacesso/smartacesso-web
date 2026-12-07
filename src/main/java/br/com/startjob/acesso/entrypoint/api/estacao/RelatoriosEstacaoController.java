package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.acesso.AcessoHistorico;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.HistoricoAcessoGateway;
import br.com.startjob.acesso.core.usecase.relatorio.ConsultarOcupacaoUseCase;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Relatórios do desktop (relatorios/acessos, excel e ocupacao do DesktopParidadeApi) e o histórico que as
 * estações secundárias baixam (requestAccessHistory do DesktopApiService), com o cliente do JWT de estação.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: relatórios", description = "Relatórios do desktop e histórico das estações")
public class RelatoriosEstacaoController {

    /** LIMITE do legado para o relatório do desktop. */
    static final int LIMITE_RELATORIO = 4000;
    static final int HISTORICO_PADRAO = 200;
    static final int HISTORICO_MAXIMO = 500;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final HistoricoAcessoGateway historico;
    private final ConsultarOcupacaoUseCase ocupacao;

    public record AcessoItem(String matricula, String nome, String empresa, String data, String equipamento,
                             String tipo, String sentido) {
    }

    public record ArquivoItem(String nomeArquivo, String base64) {
    }

    public record OcupacaoItem(Integer hora, Long quantidade) {
    }

    @Operation(summary = "Acessos do período (tipo PEDESTRE, VISITANTE ou MANUAL), até 4000 linhas")
    @GetMapping("/relatorios/acessos")
    public ResponseEntity<?> acessos(@RequestParam(value = "client", required = false) Long client,
                                     @RequestParam(value = "tipo", required = false) String tipo,
                                     @RequestParam(value = "inicio", required = false) String inicio,
                                     @RequestParam(value = "fim", required = false) String fim,
                                     @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> linhas(estacao.clienteId(), tipo, inicio, fim));
    }

    @Operation(summary = "Mesmo relatório em .xlsx, em Base64")
    @GetMapping("/relatorios/acessos/excel")
    public ResponseEntity<?> excel(@RequestParam(value = "client", required = false) Long client,
                                   @RequestParam(value = "tipo", required = false) String tipo,
                                   @RequestParam(value = "inicio", required = false) String inicio,
                                   @RequestParam(value = "fim", required = false) String fim,
                                   @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> {
            List<List<String>> linhas = linhas(estacao.clienteId(), tipo, inicio, fim).stream()
                    .map(a -> List.of(a.matricula(), a.nome(), a.empresa(), a.data(), vazio(a.equipamento()),
                            vazio(a.tipo()), vazio(a.sentido())))
                    .toList();
            byte[] arquivo = PlanilhaXlsx.gerar("Acessos",
                    List.of("Matrícula", "Nome", "Empresa", "Data", "Equipamento", "Tipo", "Sentido"), linhas);
            return new ArquivoItem("relatorio-" + (tipo == null ? "acessos" : tipo.toLowerCase()) + ".xlsx",
                    Base64.getEncoder().encodeToString(arquivo));
        });
    }

    @Operation(summary = "Pessoas dentro em cada hora do dia (yyyy-MM-dd; sem data, hoje)")
    @GetMapping("/relatorios/ocupacao")
    public ResponseEntity<?> ocupacao(@RequestParam(value = "client", required = false) Long client,
                                      @RequestParam(value = "data", required = false) String data,
                                      @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> ocupacao.doCliente(estacao.clienteId(), dia(data), null, null).horas().stream()
                .filter(h -> h.presentes() != null && h.presentes() > 0)
                .map(h -> new OcupacaoItem(h.hora(), h.presentes().longValue()))
                .toList());
    }

    @Operation(summary = "Histórico do cliente no formato do registerlog, para estações secundárias espelharem",
            description = "from e to em epoch ms; offset e limit (até 500, padrão 200). Sem INDEFINIDO.")
    @GetMapping("/requestAccessHistory")
    public ResponseEntity<List<Map<String, Object>>> requestAccessHistory(
            @RequestParam(value = "from", required = false) Long from,
            @RequestParam(value = "to", required = false) Long to,
            @RequestParam(value = "offset", required = false) Integer offset,
            @RequestParam(value = "limit", required = false) Integer limit,
            @AuthenticationPrincipal StationPrincipal estacao) {
        if (from == null || to == null) {
            return ResponseEntity.badRequest().body(List.of());
        }
        try {
            int off = offset != null && offset >= 0 ? offset : 0;
            int lim = limit != null && limit > 0 ? Math.min(limit, HISTORICO_MAXIMO) : HISTORICO_PADRAO;
            Long cliente = estacao.clienteId();
            List<Map<String, Object>> r = new ArrayList<>();
            for (AcessoHistorico a : historico.periodo(cliente, instante(from), instante(to), off, lim)) {
                if (a.data() == null) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("idLoggedUser", "");
                item.put("idPedestrian", a.idPedestre() == null ? "" : String.valueOf(a.idPedestre()));
                item.put("accessDate", String.valueOf(a.data().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()));
                item.put("status", vazio(a.tipo()));
                item.put("location", vazio(a.local()));
                item.put("reason", vazio(a.razao()));
                item.put("direction", a.sentido() == null ? "ENTRADA" : a.sentido());
                item.put("equipament", a.equipamento() == null ? "--" : a.equipamento());
                item.put("bloquearSaida", false);
                item.put("cartaoAcessoRecebido", vazio(a.cartao()));
                item.put("pedestreUniqueId", vazio(a.uniqueIdPedestre()));
                item.put("idCliente", String.valueOf(cliente));
                r.add(item);
            }
            return ResponseEntity.ok(r);
        } catch (RuntimeException e) {
            log.error("Erro em /access/requestAccessHistory", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(List.of());
        }
    }

    /** Como o legado: tipo PEDESTRE (padrão), VISITANTE ou MANUAL (sem pessoa). */
    private List<AcessoItem> linhas(Long cliente, String tipo, String inicio, String fim) {
        LocalDate de = dia(inicio);
        LocalDate ate = fim == null || fim.isBlank() ? de : dia(fim);
        String filtro = tipo == null ? "PEDESTRE" : tipo.toUpperCase();
        List<AcessoItem> r = new ArrayList<>();
        for (AcessoHistorico a : historico.periodo(cliente, de.atStartOfDay(), ate.atTime(LocalTime.MAX), 0,
                LIMITE_RELATORIO)) {
            boolean manual = a.idPedestre() == null;
            boolean visitante = TipoPedestre.VISITANTE.equals(a.tipoPedestre());
            if (("MANUAL".equals(filtro) && !manual) || ("VISITANTE".equals(filtro) && !visitante)
                    || ("PEDESTRE".equals(filtro) && (manual || visitante))) {
                continue;
            }
            r.add(new AcessoItem(vazio(a.matricula()), vazio(a.nome()), vazio(a.empresa()),
                    a.data() == null ? "" : a.data().format(DATA), a.equipamento(), a.tipo(), a.sentido()));
        }
        return r;
    }

    private static LocalDate dia(String v) {
        if (v == null || v.isBlank()) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(v.length() >= 10 ? v.substring(0, 10) : v);
        } catch (RuntimeException e) {
            throw new BusinessException("Data inválida: " + v);
        }
    }

    private static LocalDateTime instante(long epoch) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epoch), ZoneId.systemDefault());
    }

    private static String vazio(String s) {
        return s == null ? "" : s;
    }

    private static ResponseEntity<?> executar(Supplier<Object> acao) {
        try {
            return ResponseEntity.ok(acao.get());
        } catch (BusinessException e) {
            return erro(e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro nos relatórios pela estação", e);
            return erro("Não foi possível gerar o relatório.");
        }
    }

    private static ResponseEntity<Map<String, String>> erro(String mensagem) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", mensagem));
    }
}
