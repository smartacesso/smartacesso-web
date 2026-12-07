package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.avisoapp.AvisoAppResumo;
import br.com.startjob.acesso.core.domain.correspondencia.Correspondencia;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.portaria.PortariaEstacaoUseCase;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Correspondências e avisos do app pelo desktop da portaria (DesktopModulosApi do legado), nos mesmos caminhos e
 * JSON: datas "yyyy-MM-ddTHH:mm:ss" no horário do servidor, erro 400/404 com {"message"} e exclusão 204.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: portaria", description = "Correspondências e avisos operados pelo desktop")
public class PortariaEstacaoController {

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final PortariaEstacaoUseCase useCase;

    public record CorrespondenciaRequest(Long id, Long destinatarioId, String tipo, String codigoRastreio,
                                         String observacao, String fotoBase64) {
    }

    public record RetiradaRequest(String nomeQuemRetirou, String documentoQuemRetirou) {
    }

    public record AvisoRequest(Long id, String titulo, String descricao, String dataPublicacao, String imagemBase64,
                               Boolean removerImagem) {
    }

    public record CorrespondenciaItem(Long id, String tipo, String codigoRastreio, String observacao,
                                      String confirmaRetirada, String dataRecebimento, String dataRetirada,
                                      Long destinatarioId, String destinatarioNome, String nomeQuemRetirou,
                                      String documentoQuemRetirou, Boolean temFoto, String fotoBase64) {
        static CorrespondenciaItem de(Correspondencia c, boolean comFoto) {
            boolean foto = comFoto && c.getFotoVolume() != null && c.getFotoVolume().length > 0;
            return new CorrespondenciaItem(c.getId(), c.getTipo(), c.getCodigoRastreio(), c.getObservacao(),
                    c.getConfirmaRetirada(), data(c.getDataRecebimento()), data(c.getDataRetirada()),
                    c.getDestinatario() == null ? null : c.getDestinatario().getId(),
                    c.getDestinatario() == null ? null : c.getDestinatario().getNome(),
                    c.getNomeQuemRetirou(), c.getDocumentoQuemRetirou(), foto ? Boolean.TRUE : null,
                    foto ? Base64.getEncoder().encodeToString(c.getFotoVolume()) : null);
        }
    }

    public record AvisoItem(Long id, String titulo, String descricao, String dataPublicacao, Boolean temImagem,
                            String imagemBase64) {
        static AvisoItem de(AvisoAppResumo a) {
            return new AvisoItem(a.getId(), a.getTitulo(), a.getDescricao(), data(a.getDataPublicacao()),
                    Boolean.TRUE.equals(a.getPossuiImagem()), null);
        }

        static AvisoItem de(AvisoApp a) {
            boolean img = a.possuiImagem();
            return new AvisoItem(a.getId(), a.getTitulo(), a.getDescricao(), data(a.getDataPublicacao()),
                    img ? Boolean.TRUE : null, img ? Base64.getEncoder().encodeToString(a.getImagem()) : null);
        }
    }

    @Operation(summary = "Correspondências do cliente; retirada (S/N) e data (yyyy-MM-dd) filtram")
    @GetMapping("/correspondencias")
    public ResponseEntity<?> correspondencias(@RequestParam(value = "client", required = false) Long client,
                                              @RequestParam(value = "retirada", required = false) String retirada,
                                              @RequestParam(value = "data", required = false) String data,
                                              @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro(HttpStatus.BAD_REQUEST, "Cliente é obrigatório.");
        }
        return executar(() -> useCase.correspondencias(estacao.clienteId(), retirada, dia(data)).stream()
                .map(c -> CorrespondenciaItem.de(c, false)).toList());
    }

    @Operation(summary = "Uma correspondência, com a foto do volume")
    @GetMapping("/correspondencias/{id}")
    public ResponseEntity<?> correspondencia(@PathVariable Long id, @AuthenticationPrincipal StationPrincipal estacao) {
        return useCase.correspondencia(estacao.clienteId(), id)
                .<ResponseEntity<?>>map(c -> ResponseEntity.ok(CorrespondenciaItem.de(c, true)))
                .orElseGet(() -> erro(HttpStatus.NOT_FOUND, "Correspondência não encontrada."));
    }

    @Operation(summary = "Registra ou edita correspondência; a nova avisa o destinatário no app")
    @PostMapping("/correspondencias")
    public ResponseEntity<?> salvarCorrespondencia(@RequestParam(value = "user", required = false) Long user,
                                                   @RequestBody(required = false) CorrespondenciaRequest body,
                                                   @AuthenticationPrincipal StationPrincipal estacao) {
        if (body == null) {
            return erro(HttpStatus.BAD_REQUEST, "Cliente e dados são obrigatórios.");
        }
        return executar(() -> CorrespondenciaItem.de(useCase.salvarCorrespondencia(estacao.clienteId(), user,
                body.id(), body.destinatarioId(), body.tipo(), body.codigoRastreio(), body.observacao(),
                base64(body.fotoBase64())), true));
    }

    @Operation(summary = "Confirma a retirada")
    @PostMapping("/correspondencias/{id}/retirada")
    public ResponseEntity<?> retirada(@PathVariable Long id, @RequestBody(required = false) RetiradaRequest body,
                                      @AuthenticationPrincipal StationPrincipal estacao) {
        return executar(() -> CorrespondenciaItem.de(useCase.confirmarRetirada(estacao.clienteId(), id,
                body == null ? null : body.nomeQuemRetirou(), body == null ? null : body.documentoQuemRetirou()), true));
    }

    @DeleteMapping("/correspondencias/{id}")
    public ResponseEntity<?> excluirCorrespondencia(@PathVariable Long id,
                                                    @AuthenticationPrincipal StationPrincipal estacao) {
        return semConteudo(() -> useCase.excluirCorrespondencia(estacao.clienteId(), id));
    }

    @Operation(summary = "Avisos do app do cliente")
    @GetMapping("/avisos")
    public ResponseEntity<?> avisos(@RequestParam(value = "client", required = false) Long client,
                                    @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro(HttpStatus.BAD_REQUEST, "Cliente é obrigatório.");
        }
        return executar(() -> useCase.avisos(estacao.clienteId()).stream().map(AvisoItem::de).toList());
    }

    @GetMapping("/avisos/{id}")
    public ResponseEntity<?> aviso(@PathVariable Long id, @AuthenticationPrincipal StationPrincipal estacao) {
        return useCase.aviso(estacao.clienteId(), id)
                .<ResponseEntity<?>>map(a -> ResponseEntity.ok(AvisoItem.de(a)))
                .orElseGet(() -> erro(HttpStatus.NOT_FOUND, "Aviso não encontrado."));
    }

    @Operation(summary = "Cria ou edita aviso; manda push aos moradores")
    @PostMapping("/avisos")
    public ResponseEntity<?> salvarAviso(@RequestBody(required = false) AvisoRequest body,
                                         @AuthenticationPrincipal StationPrincipal estacao) {
        if (body == null || body.titulo() == null || body.titulo().isBlank()) {
            return erro(HttpStatus.BAD_REQUEST, "Título é obrigatório.");
        }
        return executar(() -> AvisoItem.de(useCase.salvarAviso(estacao.clienteId(), body.id(), body.titulo(),
                body.descricao(), dataHora(body.dataPublicacao()), base64(body.imagemBase64()),
                Boolean.TRUE.equals(body.removerImagem()))));
    }

    @DeleteMapping("/avisos/{id}")
    public ResponseEntity<?> excluirAviso(@PathVariable Long id, @AuthenticationPrincipal StationPrincipal estacao) {
        return semConteudo(() -> useCase.excluirAviso(estacao.clienteId(), id));
    }

    private static ResponseEntity<?> executar(Supplier<Object> acao) {
        try {
            return ResponseEntity.ok(acao.get());
        } catch (PortariaEstacaoUseCase.NaoEncontrado e) {
            return erro(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (BusinessException e) {
            return erro(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro na portaria da estação", e);
            return erro(HttpStatus.BAD_REQUEST, "Não foi possível concluir a operação.");
        }
    }

    private static ResponseEntity<?> semConteudo(Runnable acao) {
        try {
            acao.run();
            return ResponseEntity.noContent().build();
        } catch (PortariaEstacaoUseCase.NaoEncontrado e) {
            return erro(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro na portaria da estação", e);
            return erro(HttpStatus.BAD_REQUEST, "Não foi possível excluir.");
        }
    }

    private static ResponseEntity<Map<String, String>> erro(HttpStatus status, String mensagem) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(Map.of("message", mensagem));
    }

    static String data(LocalDateTime d) {
        return d == null ? null : d.format(DATA_HORA);
    }

    private static LocalDate dia(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return LocalDate.parse(valor.length() >= 10 ? valor.substring(0, 10) : valor);
    }

    /** "yyyy-MM-dd" vira meia-noite; com hora, usa HH:mm (posições 11 a 16), como o legado. */
    static LocalDateTime dataHora(String valor) {
        LocalDate d = dia(valor);
        if (d == null) {
            return null;
        }
        if (valor.length() <= 10) {
            return d.atStartOfDay();
        }
        return d.atTime(LocalTime.parse(valor.substring(11, 16)));
    }

    private static byte[] base64(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.contains(",") && valor.startsWith("data:") ? valor.substring(valor.indexOf(',') + 1) : valor;
        return Base64.getMimeDecoder().decode(v.trim());
    }
}
