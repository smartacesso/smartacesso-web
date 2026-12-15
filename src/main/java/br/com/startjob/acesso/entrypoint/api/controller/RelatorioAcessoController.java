package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.relatorio.FiltroAcessos;
import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.domain.relatorio.TipoAcesso;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.relatorio.RelatorioAcessosUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.AcessoLinhaResponse;
import br.com.startjob.acesso.entrypoint.api.dto.PageResponse;
import br.com.startjob.acesso.entrypoint.api.dto.SerieAcessosResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Relatório de acessos. O período vai de {@code de} até {@code ate}, os dois dias inclusive.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/relatorios/acessos")
@Tag(name = "Relatório de acessos", description = "Acessos por período, com gráfico e exportação")
public class RelatorioAcessoController {

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final RelatorioAcessosUseCase relatorioAcessosUseCase;

    @Operation(summary = "Acessos paginados, do mais recente para o mais antigo")
    @GetMapping
    public ResponseEntity<PageResponse<AcessoLinhaResponse>> buscar(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) String sentido,
            @RequestParam(required = false) String equipamento,
            @RequestParam(required = false) String origem,
            @RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) String nome,
            Pageable pageable) {
        FiltroAcessos filtro = filtro(de, ate, tipo, sentido, equipamento, origem, empresaId, nome);
        return ResponseEntity.ok(PageResponse.from(
                relatorioAcessosUseCase.buscar(filtro, pageable).map(AcessoLinhaResponse::from)));
    }

    @Operation(summary = "Totais para o gráfico: por hora (um dia) ou por dia, e por equipamento")
    @GetMapping("/serie")
    public ResponseEntity<SerieAcessosResponse> serie(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) String sentido,
            @RequestParam(required = false) String equipamento,
            @RequestParam(required = false) String origem,
            @RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) String nome) {
        FiltroAcessos filtro = filtro(de, ate, tipo, sentido, equipamento, origem, empresaId, nome);
        return ResponseEntity.ok(SerieAcessosResponse.from(relatorioAcessosUseCase.serie(filtro)));
    }

    @Operation(summary = "Equipamentos que aparecem nos acessos dos últimos 90 dias")
    @GetMapping("/equipamentos")
    public ResponseEntity<List<br.com.startjob.acesso.core.domain.relatorio.EquipamentoDoFiltro>> equipamentos() {
        return ResponseEntity.ok(relatorioAcessosUseCase.equipamentos());
    }

    @Operation(summary = "Exporta os acessos do filtro em CSV (abre no Excel). Limite de 100 mil linhas")
    @GetMapping(value = "/exportar", produces = "text/csv")
    public ResponseEntity<byte[]> exportar(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) String sentido,
            @RequestParam(required = false) String equipamento,
            @RequestParam(required = false) String origem,
            @RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) String nome) {
        FiltroAcessos filtro = filtro(de, ate, tipo, sentido, equipamento, origem, empresaId, nome);

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(bytes, StandardCharsets.UTF_8))) {
            out.print('﻿'); // BOM: o Excel abre com acentos certos
            out.print("Data;Pessoa;Tipo;Matrícula;Empresa;Equipamento;Local;Sentido;Resultado;Motivo;Cartão\r\n");
            relatorioAcessosUseCase.exportar(filtro, linha -> out.print(csv(linha)));
        }

        String nomeArquivo = "acessos_" + de + "_a_" + ate + ".csv";
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nomeArquivo).build().toString())
                .body(bytes.toByteArray());
    }

    static FiltroAcessos filtro(LocalDate de, LocalDate ate, String tipo, String sentido,
                                        String equipamento, String origem, Long empresaId, String nome) {
        if (ate.isBefore(de)) {
            throw new BusinessException("A data final deve ser igual ou depois da inicial.");
        }
        return new FiltroAcessos(null, de.atStartOfDay(), ate.plusDays(1).atStartOfDay(),
                enumOuNulo(TipoAcesso.class, tipo), vazioParaNulo(sentido), vazioParaNulo(equipamento),
                enumOuNulo(OrigemAcesso.class, origem), empresaId, vazioParaNulo(nome));
    }

    private static <E extends Enum<E>> E enumOuNulo(Class<E> tipo, String valor) {
        String v = vazioParaNulo(valor);
        if (v == null) {
            return null;
        }
        try {
            return Enum.valueOf(tipo, v.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Valor inválido: " + v);
        }
    }

    private static String vazioParaNulo(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String csv(LinhaAcesso l) {
        AcessoLinhaResponse r = AcessoLinhaResponse.from(l);
        return String.join(";",
                celula(l.data() == null ? null : DATA_HORA.format(l.data())),
                celula(r.nome() != null ? r.nome()
                        : r.origem() == OrigemAcesso.NAO_IDENTIFICADO ? "(não identificado)" : "(liberação manual)"),
                celula(switch (r.origem()) {
                    case PEDESTRE -> "Pedestre";
                    case VISITANTE -> "Visitante";
                    case LIBERACAO_MANUAL -> "Liberação manual";
                    case NAO_IDENTIFICADO -> "Não identificado";
                }),
                celula(r.matricula()),
                celula(r.empresa()),
                celula(r.equipamento()),
                celula(r.local()),
                celula(r.sentido()),
                celula(resultado(r.tipo())),
                celula(r.razao()),
                celula(r.cartao())) + "\r\n";
    }

    private static String resultado(String tipo) {
        TipoAcesso t = TipoAcesso.de(tipo);
        if (t == null) {
            return tipo;
        }
        return switch (t) {
            case ATIVO -> "Liberado";
            case INATIVO -> "Negado";
            case INDEFINIDO -> "Não girou";
        };
    }

    /** Escapa aspas e impede fórmula do Excel em texto vindo do cadastro. */
    private static String celula(String valor) {
        if (valor == null) {
            return "";
        }
        String v = valor;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(";") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
