package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.importacao.ImportarPessoasUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Importação de pessoas por planilha CSV: pré-visualização, importação e o modelo para baixar. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/pedestres/importacao")
@Tag(name = "Importação de pessoas", description = "Planilha CSV com pré-visualização e relatório por linha")
public class ImportacaoPessoasController {

    static final String MODELO = "Nome;CPF;Matrícula;Cartão;E-mail;Celular;Telefone;Empresa;Departamento;Cargo;Tipo;"
            + "Observação\r\nMARIA DA SILVA;529.982.247-25;1001;123456;maria@exemplo.com;(31) 99999-0000;;Apto 101;;;"
            + "Pedestre;\r\n";

    private final ImportarPessoasUseCase useCase;

    @Operation(summary = "O que a planilha vai criar, atualizar ou recusar, sem gravar nada")
    @PostMapping(value = "/previa", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportarPessoasUseCase.Resultado> previa(@RequestParam("arquivo") MultipartFile arquivo) {
        return ResponseEntity.ok(useCase.previa(bytes(arquivo)));
    }

    @Operation(summary = "Grava as linhas válidas e devolve o relatório linha a linha")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportarPessoasUseCase.Resultado> importar(@RequestParam("arquivo") MultipartFile arquivo) {
        return ResponseEntity.ok(useCase.importar(bytes(arquivo)));
    }

    @Operation(summary = "Modelo da planilha (CSV com ;)")
    @GetMapping(value = "/modelo", produces = "text/csv")
    public ResponseEntity<byte[]> modelo() {
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] texto = MODELO.getBytes(StandardCharsets.UTF_8);
        byte[] r = new byte[bom.length + texto.length];
        System.arraycopy(bom, 0, r, 0, bom.length);
        System.arraycopy(texto, 0, r, bom.length, texto.length);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("modelo-importacao-pessoas.csv").build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(r);
    }

    private static byte[] bytes(MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new BusinessException("Envie a planilha em CSV.");
        }
        if (arquivo.getSize() > ImportarPessoasUseCase.MAX_BYTES) {
            throw new BusinessException("A planilha pode ter no máximo 5 MB.");
        }
        try {
            return arquivo.getBytes();
        } catch (IOException e) {
            throw new BusinessException("Não foi possível ler a planilha.");
        }
    }
}
