package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;
import br.com.startjob.acesso.core.domain.pedestre.PedestreResumo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.usecase.pedestre.AlterarPedestresEmLoteUseCase;
import br.com.startjob.acesso.core.usecase.pedestre.ListarPedestresEmLoteUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.AlteracaoEmLoteRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

/** Lista de pessoas: selecionar o filtro inteiro, alterar em lote e exportar. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/pedestres")
@Tag(name = "Pessoas em lote", description = "Seleção pelo filtro, alteração em lote e exportação")
public class PedestreLoteController {

    private final AlterarPedestresEmLoteUseCase alterarEmLote;
    private final ListarPedestresEmLoteUseCase listarEmLote;

    @Operation(summary = "Ids de todos os cadastros do filtro (até o limite da alteração em lote)")
    @GetMapping("/ids")
    public ResponseEntity<ListarPedestresEmLoteUseCase.Selecao> ids(@ModelAttribute PedestreFiltro filtro) {
        return ResponseEntity.ok(listarEmLote.ids(filtro));
    }

    @Operation(summary = "Altera situação, empresa, regra ou 'sempre liberado' dos cadastros selecionados")
    @PostMapping("/lote")
    public ResponseEntity<Map<String, Integer>> alterar(@RequestBody AlteracaoEmLoteRequest request) {
        int alterados = alterarEmLote.execute(request.tipo(), request.ids(), request.toDomain());
        return ResponseEntity.ok(Map.of("alterados", alterados));
    }

    @Operation(summary = "Exporta os cadastros do filtro em CSV (abre no Excel). Sem CPF, RG nem contato")
    @GetMapping(value = "/exportar", produces = "text/csv")
    public ResponseEntity<byte[]> exportar(@ModelAttribute PedestreFiltro filtro) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.writeBytes(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(bytes, StandardCharsets.UTF_8))) {
            out.print("Matrícula;Nome;Tipo;Situação;Empresa;Departamento;Centro de custo;Cargo;Regra;Cartão;Foto\r\n");
            listarEmLote.exportar(filtro, p -> out.print(linha(p)));
        }
        String nome = (filtro.getTipo() == TipoPedestre.VISITANTE ? "visitantes_" : "pedestres_") + LocalDate.now() + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nome).build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(bytes.toByteArray());
    }

    private static String linha(PedestreResumo p) {
        return String.join(";",
                celula(p.getMatricula()),
                celula(p.getNome()),
                celula(p.getTipo() == TipoPedestre.VISITANTE ? "Visitante" : "Pedestre"),
                celula(p.getStatus() == Status.INATIVO ? "Inativo" : "Ativo"),
                celula(p.getNomeEmpresa()),
                celula(p.getNomeDepartamento()),
                celula(p.getNomeCentroCusto()),
                celula(p.getNomeCargo()),
                celula(p.getNomeRegraAtiva()),
                celula(p.getCodigoCartaoAcesso()),
                celula(Boolean.TRUE.equals(p.getPossuiFoto()) ? "Sim" : "Não")) + "\r\n";
    }

    /** Aspas no texto e proteção contra fórmula no Excel (=, +, -, @). */
    private static String celula(String valor) {
        if (valor == null) {
            return "";
        }
        String v = valor.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ");
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        return "\"" + v + "\"";
    }
}
