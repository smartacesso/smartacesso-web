package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.ExportacaoPedestreGateway;
import br.com.startjob.acesso.core.usecase.convite.ConviteVisitanteUseCase;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Pedestres pelo desktop (exportar, exportar-fotos, importar e link-facial do DesktopParidadeApi), com o cliente do JWT de
 * estação. O envio do link por e-mail depende do SMTP, que a web nova ainda não tem.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access/pedestres", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: pedestres", description = "Exportações e link facial pelo desktop")
public class PedestresEstacaoController {

    /** LIMITE do legado para as listas do desktop. */
    static final int LIMITE = 4000;

    private final ExportacaoPedestreGateway exportacao;
    private final ConviteVisitanteUseCase convites;
    private final br.com.startjob.acesso.core.usecase.email.NotificacaoEmailUseCase emails;
    private final br.com.startjob.acesso.core.gateway.ClienteGateway clientes;
    private final br.com.startjob.acesso.core.usecase.importacao.ImportarPessoasUseCase importacao;

    public record IdsRequest(List<Long> ids) {
    }

    /** separador fica por compatibilidade: a leitura descobre o separador pelo cabeçalho. */
    public record ImportarRequest(String conteudoBase64, String separador) {
    }

    public record ArquivoItem(String nomeArquivo, String base64) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record LinkItem(String url, String nome, String celular, String email, Long validadeDias,
                           String enviadoPara) {
    }

    @Operation(summary = "Planilha .xlsx (Base64) dos pedestres escolhidos; sem ids, de todos os pedestres")
    @PostMapping("/exportar")
    public ResponseEntity<?> exportar(@RequestBody(required = false) IdsRequest b,
                                      @AuthenticationPrincipal StationPrincipal estacao) {
        return executar("Não foi possível exportar os pedestres.", () -> {
            List<List<String>> linhas = exportacao.pedestres(estacao.clienteId(), b == null ? null : b.ids(), LIMITE)
                    .stream()
                    .map(p -> List.of(vazio(p.nome()), vazio(p.cpf()), vazio(p.matricula()), vazio(p.empresa()),
                            vazio(p.tipo()), p.sempreLiberado() ? "Sim" : "Não"))
                    .toList();
            byte[] arquivo = PlanilhaXlsx.gerar("Pedestres",
                    List.of("Nome", "CPF", "Matrícula", "Empresa", "Tipo", "Sempre liberado"), linhas);
            return new ArquivoItem("pedestres.xlsx", Base64.getEncoder().encodeToString(arquivo));
        });
    }

    @Operation(summary = "Zip (Base64) com as fotos dos pedestres escolhidos")
    @PostMapping("/exportar-fotos")
    public ResponseEntity<?> exportarFotos(@RequestBody(required = false) IdsRequest b,
                                           @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null || b.ids() == null || b.ids().isEmpty()) {
            return erro("Selecione os pedestres.");
        }
        return executar("Não foi possível exportar as fotos.", () -> {
            List<ExportacaoPedestreGateway.FotoPedestre> fotos = exportacao.fotos(estacao.clienteId(), b.ids());
            if (fotos.isEmpty()) {
                throw new BusinessException("Nenhuma foto encontrada.");
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
                for (ExportacaoPedestreGateway.FotoPedestre f : fotos) {
                    zip.putNextEntry(new ZipEntry(f.id() + "-" + sanitizar(f.nome()) + ".jpg"));
                    zip.write(f.foto());
                    zip.closeEntry();
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return new ArquivoItem("fotos-pedestres.zip", Base64.getEncoder().encodeToString(buffer.toByteArray()));
        });
    }

    @Operation(summary = "Importa pessoas de uma planilha CSV com cabeçalho (Base64)")
    @PostMapping("/importar")
    public ResponseEntity<?> importar(@RequestBody(required = false) ImportarRequest b,
                                      @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null || b.conteudoBase64() == null || b.conteudoBase64().isBlank()) {
            return erro("Arquivo é obrigatório.");
        }
        return executar("Não foi possível importar o arquivo.", () -> {
            byte[] arquivo;
            try {
                arquivo = Base64.getMimeDecoder().decode(b.conteudoBase64());
            } catch (IllegalArgumentException e) {
                throw new BusinessException("Arquivo inválido.");
            }
            var r = importacao.importarNoCliente(estacao.clienteId(), arquivo);
            String msg = "Importação concluída: " + r.criar() + " criada(s), " + r.atualizar() + " atualizada(s)"
                    + (r.erros() > 0 ? ", " + r.erros() + " linha(s) com erro" : "") + ".";
            return Map.of("status", "OK", "message", msg);
        });
    }

    @Operation(summary = "Gera ou renova o link de cadastro facial do pedestre")
    @PostMapping("/{id}/link-facial")
    public ResponseEntity<?> linkFacial(@PathVariable Long id, @AuthenticationPrincipal StationPrincipal estacao) {
        return executar("Não foi possível gerar o link facial.", () -> {
            ConviteVisitanteUseCase.LinkFacial l = convites.linkPrecadastroNoCliente(estacao.clienteId(), id);
            return new LinkItem(l.url(), l.nome(), l.celular(), l.email(), l.validadeDias(), null);
        });
    }

    @Operation(summary = "Gera o link facial e envia para o e-mail do cadastro")
    @PostMapping("/{id}/link-facial/email")
    public ResponseEntity<?> linkFacialPorEmail(@PathVariable Long id, @AuthenticationPrincipal StationPrincipal estacao) {
        return executar("Não foi possível enviar o e-mail. Verifique o servidor de e-mail da web.", () -> {
            emails.exigirServidor();
            ConviteVisitanteUseCase.LinkFacial l = convites.linkPrecadastroNoCliente(estacao.clienteId(), id);
            String unidade = clientes.findById(estacao.clienteId()).map(c -> c.getNome()).orElse(null);
            String para = emails.enviarLinkFacial(l.email(), l.nome(), unidade, l.url(), l.validadeDias());
            return new LinkItem(l.url(), l.nome(), l.celular(), l.email(), l.validadeDias(), para);
        });
    }

    private static String sanitizar(String nome) {
        return nome == null ? "foto" : nome.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    private static String vazio(String s) {
        return s == null ? "" : s;
    }

    private static ResponseEntity<?> executar(String falha, Supplier<Object> acao) {
        try {
            return ResponseEntity.ok(acao.get());
        } catch (BusinessException e) {
            return erro(e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro em pedestres pela estação", e);
            return erro(falha);
        }
    }

    private static ResponseEntity<Map<String, String>> erro(String mensagem) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", mensagem));
    }
}
